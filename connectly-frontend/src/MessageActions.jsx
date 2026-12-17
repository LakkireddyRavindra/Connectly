import { useEffect, useRef, useState } from "react";
import { Copy, Ellipsis, Pencil, Trash2, X } from "lucide-react";
import { api, problem } from "./api";
import { Notice } from "./ui";

export default function MessageActions({ message, mine, path, blocked, refresh }) {
  const modal = useRef(null);
  const [mode, setMode] = useState("menu");
  const input = useRef(null);
  const edit = mode === "edit";
  const deleting = mode === "me" || mode === "everyone";
  const preview = message.deletedAt ? "Deleted message" : message.content ||
    (message.messageType === "IMAGE" ? "Photo" : "Video");
  useEffect(() => {
    if (edit) input.current?.focus();
  }, [edit]);
  const [active, setActive] = useState(false);
  const [text, setText] = useState("");
  const [busy, saving] = useState(false);
  const [error, fail] = useState("");
  const deadline = Date.parse(message.createdAt) + 120000;
  const shared = mine && active && !message.deletedAt;
  useEffect(() => {
    if (!active) return;
    const timer = setTimeout(() => setActive(false), Math.max(0, deadline - Date.now()));
    return () => clearTimeout(timer);
  }, [active, deadline]);

  function open() {
    setText(message.content || "");
    setMode("menu");
    fail("");
    setActive(Date.now() < deadline);
    modal.current.showModal();
  }

  async function run(action) {
    const url = path + "/messages/" + message.id;
    saving(true);
    try {
      if (action === "copy") await navigator.clipboard.writeText(message.content);
      else if (action === "edit") await api.patch(url, { content: text });
      else await api.delete(url, { params: { everyone: action === "everyone" } });
      modal.current?.close();
      if (action !== "copy") refresh();
    } catch (e) {
      fail(action === "copy" ? "Clipboard unavailable." : problem(e));
    } finally {
      saving(false);
    }
  }

  return <>
    <button className="message-more" aria-label="Message actions" onClick={open}>
      <Ellipsis size={16} />
    </button>
    <dialog className="nickname-dialog message-dialog" ref={modal} aria-label="Message actions"
      onCancel={e => busy && e.preventDefault()}>
      <div className="panel-heading">
        <h2>{edit ? "Edit message" : deleting ? "Delete message?" : "Message"}</h2>
        <button className="panel-close" aria-label="Close" disabled={busy}
          onClick={() => modal.current.close()}><X size={17} /></button>
      </div>
      <fieldset disabled={busy}>
        {!edit && <div className="message-preview">{preview}</div>}
        {edit ? <>
          <textarea ref={input} aria-label="Message text" className="form-control" rows={3}
            maxLength={4000} value={text} onChange={e => setText(e.target.value)} />
          <div className="field-hint">
            {shared && !blocked ? "You can edit for 2 minutes after sending." : "Editing is no longer available."}
          </div>
        </> : deleting ? (
          <p className="delete-detail" role="status">
            {mode === "me" ? "Only you will lose this message. The other person keeps their copy."
              : shared ? "Both of you will see a deletion notice. This cannot be undone."
              : "The two-minute window has closed."}
          </p>
        ) : <>
          {shared && !blocked && message.messageType === "TEXT" &&
            <button className="action-row" onClick={() => setMode("edit")}><Pencil />Edit</button>}
          {message.content && <button className="action-row" onClick={() => run("copy")}><Copy />Copy text</button>}
          <div className="action-divider" />
          <button className="action-row destructive" onClick={() => setMode("me")}><Trash2 />Delete for me</button>
          {shared && <button className="action-row destructive" onClick={() => setMode("everyone")}>
            <Trash2 />Delete for everyone
          </button>}
        </>}
        <Notice error={error} />
        {(edit || deleting) && <div className="panel-actions">
          <button className="btn btn-light" onClick={() => modal.current.close()}>Cancel</button>
          <button className={edit ? "btn btn-primary" : "btn btn-danger"}
            disabled={edit ? !shared || blocked || !text.trim() || text === message.content : mode === "everyone" && !shared}
            onClick={() => run(mode)}>
            {busy ? "Working…" : edit ? "Save edit" : mode === "me" ? "Delete for me" : "Delete for everyone"}
          </button>
        </div>}
      </fieldset>
    </dialog>
  </>;
}
