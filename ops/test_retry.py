import unittest
from types import SimpleNamespace as Obj
from unittest.mock import Mock, patch
import retry


class RetryTests(unittest.TestCase):
    def setUp(self):
        self.rm = Mock()
        self.rm.get_stack.return_value.data = Obj(display_name="connectly-server-stack",
                                                  variables={}, compartment_id="root")
        self.job = Obj(id="job", operation="APPLY", lifecycle_state="FAILED",
                       time_created=retry.datetime(2025, 1, 1, tzinfo=retry.timezone.utc))
        self.rm.list_jobs.return_value.data = [self.job]
        self.rm.get_job_logs_content.return_value.data = (
            "Plan: 1 to add, 0 to change, 0 to destroy.\n"
            "Error: 500-InternalError, Out of host capacity.\nLaunchInstance")
        self.rm.create_job.return_value.data.lifecycle_state = "ACCEPTED"

    def run_once(self, instances=(), config=b"ok"):
        with patch("retry.configuration", return_value=config), patch(
                "oci.pagination.list_call_get_all_results", return_value=Obj(data=instances)):
            return retry.attempt(self.rm, Mock(), "stack", b"ok")

    def test_capacity(self):
        self.assertIn("ACCEPTED", self.run_once()[0])
        self.rm.create_job.assert_called_once()
        self.assertEqual(self.rm.create_job.call_args.args[0].job_operation_details.operation, "PLAN")

    def test_apply_only_matching_plan(self):
        self.job.operation = "PLAN"
        self.job.display_name = retry.PLAN
        self.job.lifecycle_state = "SUCCEEDED"
        with self.assertRaises(SystemExit):
            self.run_once()
        self.rm.create_job.assert_not_called()
        self.rm.get_job_logs_content.return_value.data = (
            "Plan: 1 to add, 0 to change, 0 to destroy.\n"
            "oci_core_instance.generated_oci_core_instance will be created\n"
            "VM.Standard.A1.Flex ocpus = 1 memory_in_gbs = 6 assign_public_ip = true")
        self.run_once()
        op = self.rm.create_job.call_args.args[0].job_operation_details
        self.assertEqual(op.execution_plan_job_id, self.job.id)
        self.assertEqual(op.operation, "APPLY")

    def test_stop(self):
        with self.assertRaises(SystemExit):
            self.run_once([Obj(lifecycle_state="RUNNING")])
        with self.assertRaises(SystemExit):
            self.run_once(config=b"changed")
        self.rm.get_job_logs_content.return_value.data = "Error: permission denied"
        with self.assertRaises(SystemExit):
            self.run_once()
        self.job.lifecycle_state = "SUCCEEDED"
        with self.assertRaises(SystemExit):
            self.run_once()
        self.rm.create_job.assert_not_called()

    def test_stack_variables(self):
        values = self.rm.get_stack.return_value.data.variables
        values.update(region=retry.REGION, compartment_ocid="root")
        self.assertIn("ACCEPTED", self.run_once()[0])
        for key in ("region", "compartment_ocid", "tenancy_ocid", "unexpected"):
            with patch.dict(values, {key: "wrong"}), self.assertRaises(SystemExit):
                self.run_once()

    def test_wait(self):
        self.job.time_created = retry.datetime.now(retry.timezone.utc)
        self.assertIn("Waiting", self.run_once()[0])
        self.job.lifecycle_state = "IN_PROGRESS"
        self.assertIn("running", self.run_once()[0])
        self.rm.create_job.assert_not_called()
