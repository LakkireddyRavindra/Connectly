import { useEffect, useRef, useState } from "react";
import { Ellipsis } from "lucide-react";
import { api, problem } from "./api";
import { Notice } from "./ui";

export default function MessageActions({ message, mine, path, blocked, refresh }) {
  const modal = useRef(null);
  const [edit, setEdit] = useState(false);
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
    setEdit(false);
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
    <button className="px-1" aria-label="Message actions" onClick={open}><Ellipsis size={18} /></button>
    <dialog className="nickname-dialog" ref={modal} aria-label="Message actions">
      <h2>{edit ? "Edit message" : "Message actions"}</h2>
      <fieldset disabled={busy} className="d-grid gap-2">
        {edit ? <>
          <textarea aria-label="Message text" className="form-control" rows={4} maxLength={4000}
            value={text} onChange={e => setText(e.target.value)} />
          {shared && !blocked
            ? <button disabled={!text.trim()} className="btn btn-primary" onClick={() => run("edit")}>Save edit</button>
            : <small>Editing is no longer available.</small>}
        </> : <>
          {message.content && <button className="btn btn-light" onClick={() => run("copy")}>Copy text</button>}
          {shared && !blocked && message.messageType === "TEXT" &&
            <button className="btn btn-light" onClick={() => setEdit(true)}>Edit</button>}
          <button className="btn btn-outline-danger" onClick={() => run("me")}>Delete for me</button>
          {shared && <button className="btn btn-danger" onClick={() => run("everyone")}>Delete for everyone</button>}
        </>}
        <Notice error={error} />
        <button className="btn btn-light" onClick={() => modal.current.close()}>Cancel</button>
      </fieldset>
    </dialog>
  </>;
}
