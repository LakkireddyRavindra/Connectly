import { useRef, useState } from "react";
import { useNavigate, useMatch } from "react-router-dom";
import { EllipsisVertical } from "lucide-react";
import { api, problem } from "./api";
import { Notice } from "./ui";

const options = [
  ["HIDE", "Remove from Chats", "Keeps your history. Find them in search or send or receive a message to bring them back."],
  ["CLEAR", "Clear chat", "Permanently clears your history and keeps this chat in the list."],
  ["DELETE", "Delete chat", "Permanently clears your history and removes this chat from the list."],
];

export function VisibilityOptions({ id, refresh, close }) {
  const navigate = useNavigate();
  const current = Number(useMatch("/messages/:id")?.params.id);
  const [error, fail] = useState("");
  const [busy, setBusy] = useState(false);
  async function apply(action, label, detail) {
    if (!confirm(label + "? " + detail + " The other person keeps their history.")) return;
    setBusy(true);
    try {
      await api.post("/conversations/" + id + "/visibility", null, { params: { action } });
      close();
      if (current === id && action !== "CLEAR") navigate("/", { replace: true });
      refresh();
    } catch (e) {
      fail(problem(e));
    } finally {
      setBusy(false);
    }
  }
  return <div className="d-grid gap-2 mt-3">
    {options.map(([action, label, detail]) =>
      <button key={action} disabled={busy} title={detail}
        className={action === "DELETE" ? "btn btn-outline-danger" : "btn btn-light"}
        onClick={() => apply(action, label, detail)}>{label}</button>)}
    <Notice error={error} />
  </div>;
}

export default function ChatVisibility({ id, peer, refresh }) {
  const modal = useRef(null);
  const close = () => modal.current?.close();
  return <>
    <button className="icon" aria-label={"Chat options for @" + peer.username}
      onClick={() => modal.current.showModal()}><EllipsisVertical size={18} /></button>
    <dialog ref={modal} className="nickname-dialog" aria-label="Chat options">
      <h2>{peer.nickname || peer.displayName}</h2>
      <small>@{peer.username} · Only affects your side</small>
      <VisibilityOptions id={id} refresh={refresh} close={close} />
      <button className="btn btn-light mt-3" onClick={close}>Cancel</button>
    </dialog>
  </>;
}
