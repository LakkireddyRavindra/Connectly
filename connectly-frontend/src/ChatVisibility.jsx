import { useEffect, useRef, useState } from "react";
import { useNavigate, useMatch } from "react-router-dom";
import { EllipsisVertical, UserMinus, Eraser, Trash2 } from "lucide-react";
import { api, problem } from "./api";
import { Notice } from "./ui";

const options = [
  ["HIDE", "Remove from Chats", "Keep your history. The next message brings this chat back.", UserMinus],
  ["CLEAR", "Clear chat", "Erase your history and keep this chat in the list.", Eraser],
  ["DELETE", "Delete chat", "Erase your history and remove this chat from the list.", Trash2],
];

export function VisibilityOptions({ id, refresh, close }) {
  const navigate = useNavigate();
  const current = Number(useMatch("/messages/:id")?.params.id);
  const [error, fail] = useState("");
  const [busy, setBusy] = useState(false);
  const confirmDialog = useRef(null);
  const [choice, choose] = useState(null);
  useEffect(() => {
    if (choice) confirmDialog.current.showModal();
  }, [choice]);
  async function apply(action) {
    setBusy(true);
    try {
      await api.post("/conversations/" + id + "/visibility", null, { params: { action } });
      confirmDialog.current.close();
      close();
      if (current === id && action !== "CLEAR") navigate("/", { replace: true });
      refresh();
    } catch (e) {
      fail(problem(e));
    } finally {
      setBusy(false);
    }
  }
  return <div className="visibility-options">
    {options.map(option => {
      const [action, label, detail, Icon] = option;
      return <button key={action} disabled={busy} title={detail}
        className={"action-row" + (action === "DELETE" ? " destructive" : "")}
        onClick={() => { fail(""); choose(option); }}>
        <Icon />{label}
      </button>;
    })}
    <dialog ref={confirmDialog} className="nickname-dialog" aria-label="Confirm chat action" onClose={() => choose(null)}
      onCancel={e => busy && e.preventDefault()}>
      {choice && <>
        <h2>{choice[1]}?</h2>
        <p className="delete-detail">{choice[2]} The other person keeps their history.</p>
        <Notice error={error} />
        <div className="panel-actions">
          <button disabled={busy} className="btn btn-light" onClick={() => confirmDialog.current.close()}>Cancel</button>
          <button disabled={busy} className={choice[0] === "HIDE" ? "btn btn-primary" : "btn btn-danger"}
            onClick={() => apply(choice[0])}>{choice[1]}</button>
        </div>
      </>}
    </dialog>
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
      <small>@{peer.username} Â· Only affects your side</small>
      <VisibilityOptions id={id} refresh={refresh} close={close} />
      <button className="btn btn-light mt-3" onClick={close}>Cancel</button>
    </dialog>
  </>;
}
