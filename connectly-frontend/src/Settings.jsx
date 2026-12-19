import { useRef, useState } from "react";
import { api, problem } from "./api";
import { useData, Notice } from "./ui";
import { Settings as Gear } from "lucide-react";

const system = matchMedia("(prefers-color-scheme: dark)");
function applyTheme() {
  const theme = localStorage.getItem("connectly-theme") || "system";
  document.documentElement.dataset.bsTheme =
    theme === "system" ? (system.matches ? "dark" : "light") : theme;
}
applyTheme();
system.addEventListener("change", applyTheme);

function Blocked({ id, refresh }) {
  const { data } = useData("/users/" + id);
  const [error, fail] = useState("");
  return <>
    <div className="d-flex justify-content-between align-items-center">
      <span className="text-truncate">@{data?.username || id}</span>
      <button className="btn btn-link" onClick={async () => {
        try { await api.delete("/blocks/" + id); refresh(); }
        catch (e) { fail(problem(e)); }
      }}>Unblock</button>
    </div>
    <Notice error={error} />
  </>;
}

export default function Settings({ rev, refresh }) {
  const [opened, open] = useState(false);
  const { data, error } = useData(opened ? "/blocks" : null, rev);
  const dialog = useRef(null);
  const [theme, choose] = useState(localStorage.getItem("connectly-theme") || "system");
  return <>
    <button className="settings" title="Settings" aria-label="Settings" onClick={() => { open(true); dialog.current.showModal(); }}>
      <Gear size={22} />
    </button>
    <dialog className="nickname-dialog" ref={dialog} aria-label="Settings" onClose={() => open(false)}>
      <h2>Settings</h2>
      <label className="w-100">Appearance
        <select className="form-select mt-2" value={theme} onChange={e => {
          localStorage.setItem("connectly-theme", e.target.value);
          choose(e.target.value);
          applyTheme();
        }}>
          <option value="system">System default</option>
          <option value="light">Light</option>
          <option value="dark">Dark</option>
        </select>
      </label>
      <h3 className="fs-6 mt-4">Blocked users</h3>
      <Notice error={error} />
      {data?.length === 0 && <small>No blocked users</small>}
      {data?.map(item => <Blocked key={item.userId} id={item.userId} refresh={refresh} />)}
      <button className="btn btn-primary mt-3" onClick={() => dialog.current.close()}>Done</button>
    </dialog>
  </>;
}
