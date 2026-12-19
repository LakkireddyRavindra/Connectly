"""Retry only the reviewed Connectly stack after an OCI host capacity failure."""
import hashlib
import io
import os
import re
import subprocess
import sys
import time
import zipfile
from datetime import datetime, timezone
from pathlib import Path

PROFILE = "CONNECTLY_RETRY"
REGION = "ap-hyderabad-1"
INTERVAL = 900
PLAN = "Connectly capacity check"


def require(ok, message):
    if not ok:
        raise SystemExit(message)


def configuration(data):
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        require(archive.namelist() == ["main.tf"], "Unexpected stack files.")
        return archive.read("main.tf")


def capacity_only(log):
    errors = re.findall(r"Error:\s*([^\n]+)", log)
    return (len(errors) == 1 and "500-InternalError, Out of host capacity" in errors[0]
            and "LaunchInstance" in log
            and "Plan: 1 to add, 0 to change, 0 to destroy." in log)


def cli(*args):
    launcher = Path(sys.executable).with_name("oci.exe")
    env = os.environ.copy()
    if not launcher.exists():
        packages = Path(sys.prefix).parent / "site-packages"
        env["PYTHONPATH"] = str(packages)
        launcher = packages / "bin" / "oci.exe"
    subprocess.run([str(launcher), "session", *args], check=True, env=env)


def clients():
    import oci
    config = oci.config.from_file(profile_name=PROFILE)
    require(config["region"] == REGION, "Wrong OCI region.")
    signer = oci.auth.signers.SecurityTokenSigner(
        Path(config["security_token_file"]).expanduser().read_text().strip(),
        oci.signer.load_private_key_from_file(config["key_file"]))
    return (oci.resource_manager.ResourceManagerClient(config, signer=signer),
            oci.core.ComputeClient(config, signer=signer))

def attempt(rm, compute, stack_id, expected, tenancy=None):
    import oci
    from oci.resource_manager import models
    stack = rm.get_stack(stack_id).data
    allowed = {"region": REGION, "tenancy_ocid": tenancy, "compartment_ocid": stack.compartment_id}
    require(stack.display_name == "connectly-server-stack"
            and all(key in allowed and value and value == allowed[key]
                    for key, value in (stack.variables or {}).items()),
            "Unexpected stack or variable overrides.")
    remote = rm.get_stack_tf_config(stack_id).data.content
    require(configuration(remote) == expected, "Stack configuration changed.")
    listing = oci.pagination.list_call_get_all_results
    instances = listing(compute.list_instances, stack.compartment_id).data
    require(all(vm.lifecycle_state == "TERMINATED" for vm in instances),
            "Instance present in compartment. Check Compute > Instances before retrying.")
    jobs = rm.list_jobs(stack_id=stack_id, sort_by="TIMECREATED",
                        sort_order="DESC", limit=1).data
    require(jobs, "No previous job found.")
    job = jobs[0]
    if job.lifecycle_state in ("ACCEPTED", "IN_PROGRESS"):
        return "Job still running", 30
    token = hashlib.sha256(job.id.encode()).hexdigest()
    if job.operation == "APPLY":
        require(job.lifecycle_state == "FAILED", "Apply status: " + job.lifecycle_state)
        log = rm.get_job_logs_content(job.id).data
        require(capacity_only(log), "Stopped. Review the failure in Resource Manager.")
        remaining = INTERVAL - (datetime.now(timezone.utc) - job.time_created).total_seconds()
        if remaining > 0:
            return "Waiting for retry interval", int(remaining) + 1
        name = PLAN
        operation = models.CreatePlanJobOperationDetails()
    else:
        require(job.operation == "PLAN" and job.display_name == PLAN
                and job.lifecycle_state == "SUCCEEDED", "Unexpected job. Check Resource Manager.")
        log = rm.get_job_logs_content(job.id).data
        require("Plan: 1 to add, 0 to change, 0 to destroy." in log
                and "oci_core_instance.generated_oci_core_instance will be created" in log
                and re.search(r'ocpus\s*= 1\s', log)
                and re.search(r'memory_in_gbs\s*= 6\s', log)
                and re.search(r'assign_public_ip\s*= "?true', log)
                and 'VM.Standard.A1.Flex' in log, "Unexpected plan. Review before applying.")
        name = "Connectly capacity retry"
        operation = models.CreateApplyJobOperationDetails(
            execution_plan_strategy="FROM_PLAN_JOB_ID", execution_plan_job_id=job.id)
    details = models.CreateJobDetails(stack_id=stack_id, display_name=name,
                                      job_operation_details=operation)
    response = rm.create_job(details, opc_retry_token=token)
    return name + ": " + response.data.lifecycle_state, 30


def run():
    import msvcrt
    downloads = Path.home() / "Downloads"
    originals = list(downloads.glob("ocid1.ormstack.oc1.ap-hyderabad-1.*7mi4ag7q.zip"))
    require(len(originals) == 1, "Expected the original Hyderabad stack ZIP in Downloads.")
    expected = configuration((downloads / "connectly-a1-1cpu-6gb.zip").read_bytes())
    original = configuration(originals[0].read_bytes())
    require(expected == original.replace(b'ocpus = "2"', b'ocpus = "1"')
            .replace(b'memory_in_gbs = "12"', b'memory_in_gbs = "6"')
            .replace(b'assign_public_ip = "false"', b'assign_public_ip = "true"'),
            "Unexpected local ZIP changes.")
    with (Path(sys.prefix).parent / "retry.lock").open("a+b") as lock:
        msvcrt.locking(lock.fileno(), msvcrt.LK_NBLCK, 1)
        print("Sign in to Oracle. Keep this window open. Ctrl+C stops future retries.")
        if sys.argv[1:] == ["--resume"]:
            cli("refresh", "--profile", PROFILE)
        else:
            cli("authenticate", "--region", REGION, "--profile-name", PROFILE)
        import oci
        tenancy = oci.config.from_file(profile_name=PROFILE)["tenancy"]
        refreshed = time.monotonic()
        while True:
            message, delay = attempt(*clients(), originals[0].stem, expected, tenancy)
            print(datetime.now().isoformat(timespec="seconds"), message, flush=True)
            time.sleep(delay)
            if time.monotonic() - refreshed >= INTERVAL:
                cli("refresh", "--profile", PROFILE)
                refreshed = time.monotonic()


if __name__ == "__main__":
    try:
        run()
    except KeyboardInterrupt:
        print("Stopped future retries.")
    except Exception as exc:
        sys.exit(f"Stopped: {type(exc).__name__} {getattr(exc, 'code', '')}. Check OCI and sign in again.")
