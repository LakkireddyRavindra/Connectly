import { useCallback, useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { ArrowLeft, Send, Check, CheckCheck, EllipsisVertical } from "lucide-react";
import { Avatar, Notice, useData, Loading, Empty } from "./ui";
import { Upload, Attachment } from "./Media";
import { clock } from "./Conversations";
import { api, problem } from "./api";

import { VisibilityOptions } from "./ChatVisibility";
import MessageActions from "./MessageActions";
import { mergeMessages } from "./messages";

function ChatSettings({ peer, path, onSaved, thread, refresh }) {
  const dialog = useRef(null);
  const [name, setName] = useState("");
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");

  function open() {
    setName(peer.nickname || "");
    setError("");
    dialog.current.showModal();
  }

  async function save(nickname) {
    setSaving(true);
    try {
      const { data } = await api.put(path + "/nickname", { nickname });
      onSaved(data.peer);
      dialog.current?.close();
    } catch (e) {
      setError(problem(e));
    } finally {
      setSaving(false);
    }
  }

  return (
    <>
      <button className="icon" aria-label="Chat settings" title="Chat settings" onClick={open}>
        <EllipsisVertical />
      </button>
      <dialog ref={dialog} className="nickname-dialog" aria-labelledby="nickname-title"
        onCancel={(event) => saving && event.preventDefault()}>
        <form onSubmit={(event) => { event.preventDefault(); save(name.trim()); }}>
          <h2 id="nickname-title">Chat settings</h2>
          <h3 className="fs-6">Edit nickname</h3>
          <p>Only you see this name for {peer.displayName} (@{peer.username}).</p>
          <input className="form-control" aria-label="Nickname" autoFocus maxLength={50}
            placeholder={peer.displayName} value={name} disabled={saving}
            onChange={(event) => setName(event.target.value)} />
          <Notice error={error} />
          <div className="d-flex gap-2 mt-3 flex-wrap">
            {peer.nickname && (
              <button className="btn btn-light me-auto" type="button" disabled={saving}
                onClick={() => save("")}>Reset</button>
            )}
            <button className="btn btn-light ms-auto" type="button" disabled={saving}
              onClick={() => dialog.current.close()}>Cancel</button>
            <button className="btn btn-primary" disabled={saving || !name.trim()}>
              {saving ? "Saving…" : "Save"}
            </button>
          </div>
        </form>
        <hr />
        <label className="form-check form-switch">
          <input className="form-check-input" type="checkbox" role="switch"
            checked={thread.disappearingSeconds === 86400}
            disabled={saving || thread.blockedByMe || thread.blockedMe}
            onChange={async e => {
              const enabled = e.target.checked;
              setSaving(true);
              try {
                await api.put(path + "/disappearing", null, { params: { enabled } });
                refresh();
              } catch (e) { setError(problem(e)); }
              finally { setSaving(false); }
            }} />
          Disappearing messages
        </label>
        <p className="text-body-secondary">New messages disappear for both of you after 24 hours. Turning this off keeps existing expiry times.</p>
        <VisibilityOptions id={thread.id} refresh={refresh} close={() => dialog.current?.close()} />
        <hr />
        <button className="btn btn-outline-danger w-100" disabled={saving} onClick={async () => {
          const undo = thread.blockedByMe;
          if (!undo && !confirm("Block @" + peer.username + "? Neither of you can send messages until unblocked.")) return;
          setSaving(true);
          try {
            await api[undo ? "delete" : "post"]("/blocks/" + peer.id);
            refresh();
            dialog.current.close();
          } catch (e) { setError(problem(e)); }
          finally { setSaving(false); }
        }}>{thread.blockedByMe ? "Unblock user" : "Block user"}</button>
      </dialog>
    </>
  );
}

export default function Chat({ id, user, socket, refresh, rev }) {
  const { online, connected, publish, subscribe, fail } = socket;
  const path = "/conversations/" + id;
  const [loaded, setLoaded] = useState(false),
    [attempt, retry] = useState(0);
  const { data: thread, error } = useData(path, rev + ":" + attempt);
  const lastSetting = useRef(null);
  const version = useRef(0);
  const generation = useRef(0);
  const [rows, setRows] = useState([]),
    [more, setMore] = useState(null),
    [busy, setBusy] = useState(false);
  const [draft, setDraft] = useState(""),
    [typing, setTyping] = useState(false),
    [problemText, warn] = useState("");
  const [sending, setSending] = useState(null);
  const list = useRef(),
    bottom = useRef(true),
    latest = useRef(null),
    read = useRef(null);
  const pending = useRef(null),
    stop = useRef(),
    lastType = useRef(0),
    expiry = useRef();
  const add = useCallback((items) => {
    for (const m of items) latest.current = Math.max(latest.current || 0, m.id);
    setRows((old) => mergeMessages(old, items));
  }, []);
  useEffect(() => {
    const unsubscribe = subscribe((queue, item) => {
      if (queue === "errors") {
        setSending(null);
        return;
      }
      if (item.conversationId !== id) return;
      if (queue === "messages") {
        add([
          { ...item, createdAt: item.createdAt ?? new Date().toISOString() },
        ]);
        setTyping(false);
      }
      if (
        queue === "acks" &&
        pending.current?.clientMessageId === item.clientMessageId
      ) {
        add([
          {
            ...pending.current,
            id: item.messageId,
            senderId: user.id,
            createdAt: item.createdAt,
            expiresAt: item.expiresAt,
            status: "SENT",
            messageType: "TEXT",
          },
        ]);
        pending.current = null;
        setSending(null);
        setDraft("");
        bottom.current = true;
      }
      if (queue === "typing") {
        setTyping(item.typing);
        clearTimeout(expiry.current);
        if (item.typing)
          expiry.current = setTimeout(() => setTyping(false), item.expiresInMs);
      }
      if (queue === "receipts")
        setRows((old) =>
          old.map((m) => {
            if (m.senderId !== user.id || m.status === "READ") return m;
            if (
              item.status === "READ"
                ? m.id <= item.messageId
                : m.id === item.messageId
            )
              return { ...m, status: item.status };
            return m;
          }),
        );
    });
    return () => {
      unsubscribe();
      clearTimeout(expiry.current);
      clearTimeout(stop.current);
      if (lastType.current)
        publish("typing", { conversationId: id, typing: false });
    };
  }, [id, user.id, add, subscribe, publish]);

  useEffect(() => {
    const ctrl = new AbortController();
    async function sync() {
      const changed = thread && thread.historyVersion !== version.current;
      if (changed) {
        generation.current++;
        latest.current = null;
        setRows([]);
        setMore(null);
      }
      let after = latest.current;
      if (after !== null && !connected && !attempt) return;
      warn("");
      try {
        do {
          const { data } = await api.get(path + "/messages", {
            params: after === null ? {} : { afterId: after },
            signal: ctrl.signal,
          });
          if (ctrl.signal.aborted) return;
          if (changed) version.current = thread.historyVersion;
          add(data.content);
          setLoaded(true);
          if (connected)
            for (const row of data.content)
              if (row.senderId !== user.id)
                publish("delivered", { messageId: row.id });
          if (after === null) {
            setMore(data.nextBeforeId);
            latest.current ??= 0;
            break;
          }
          after = data.nextAfterId;
          if (!data.hasNext) break;
        } while (after);
      } catch (e) {
        if (!ctrl.signal.aborted) warn(problem(e));
      }
    }
    sync();
    return () => ctrl.abort();
  }, [path, connected, user.id, add, publish, attempt, thread?.historyVersion]);
  const nextExpiry = rows.reduce((time, row) =>
    row.expiresAt ? Math.min(time, Date.parse(row.expiresAt)) : time, Infinity);
  useEffect(() => {
    if (!Number.isFinite(nextExpiry)) return;
    function expire() {
      const now = Date.now();
      if (now < nextExpiry) return;
      setRows(old => old.filter(row => !row.expiresAt || Date.parse(row.expiresAt) > now));
      refresh();
    }
    const timer = setTimeout(expire, Math.max(0, nextExpiry - Date.now()) + 5);
    document.addEventListener("visibilitychange", expire);
    return () => {
      clearTimeout(timer);
      document.removeEventListener("visibilitychange", expire);
    };
  }, [nextExpiry, refresh]);
  const last = rows.at(-1)?.id;
  const seen = useCallback(() => {
    if (
      !connected ||
      document.hidden ||
      !bottom.current ||
      !last ||
      read.current === last
    )
      return;
    if (publish("read", { conversationId: id, upToMessageId: last })) {
      read.current = last;
      setTimeout(refresh, 350);
    }
  }, [connected, id, last, publish, refresh]);
  useEffect(() => {
    if (!connected) read.current = null;
    if (bottom.current) list.current.scrollTop = list.current.scrollHeight;
    seen();
    document.addEventListener("visibilitychange", seen);
    return () => document.removeEventListener("visibilitychange", seen);
  }, [seen, connected]);
  async function older() {
    setBusy(true);
    warn("");
    const started = generation.current;
    const el = list.current,
      oldHeight = el.scrollHeight;
    try {
      const { data } = await api.get(path + "/messages", {
        params: { beforeId: more },
      });
      if (started !== generation.current) return;
      bottom.current = false;
      add(data.content);
      setMore(data.nextBeforeId);
      requestAnimationFrame(() => {
        el.scrollTop += el.scrollHeight - oldHeight;
      });
    } catch (e) {
      warn(problem(e));
    } finally {
      setBusy(false);
    }
  }
  function stopped() {
    clearTimeout(stop.current);
    lastType.current = 0;
    publish("typing", { conversationId: id, typing: false });
  }
  function change(value) {
    setDraft(value);
    if (!value.trim()) {
      stopped();
      return;
    }
    if (Date.now() - lastType.current > 1800) {
      publish("typing", { conversationId: id, typing: true });
      lastType.current = Date.now();
    }
    clearTimeout(stop.current);
    stop.current = setTimeout(stopped, 2500);
  }
  function submit(e) {
    e.preventDefault();
    if (!draft.trim() || sending || !connected) return;
    fail("");
    warn("");
    stopped();
    if (pending.current?.content !== draft)
      pending.current = {
        conversationId: id,
        clientMessageId: crypto.randomUUID(),
        content: draft,
      };
    if (publish("send", pending.current))
      setSending(pending.current.clientMessageId);
  }
  useEffect(() => {
    if (!sending) return;
    const timer = setTimeout(() => {
      setSending(null);
      warn("No confirmation received. Send again to retry.");
    }, 10000);
    return () => clearTimeout(timer);
  }, [sending]);
  const [settingNotice, notify] = useState("");
  useEffect(() => {
    const seconds = thread?.disappearingSeconds;
    if (seconds == null) return;
    if (lastSetting.current !== null && lastSetting.current !== seconds)
      notify(seconds ? "New messages disappear after 24 hours." : "Disappearing messages turned off.");
    lastSetting.current = seconds;
  }, [thread?.disappearingSeconds]);
  const [renamed, setRenamed] = useState(null);
  const peer = renamed && renamed.thread === thread ? renamed.peer : thread?.peer;
  const [showProfile, show] = useState(false);
  const { data: profile, error: bioError } = useData(showProfile && peer ? "/users/" + peer.id : null, rev);
  const blocked = thread?.blockedByMe || thread?.blockedMe;
  const chatName = peer?.nickname || peer?.displayName;
  return (
    <div className="chat">
      <header>
        <Link to="/" className="icon back" aria-label="Back to messages">
          <ArrowLeft />
        </Link>
        {peer && (
          <>
            <div className="identity" onMouseEnter={() => show(true)} onMouseLeave={() => show(false)}>
              <button className="identity-button" aria-expanded={showProfile}
                aria-describedby={showProfile ? "chat-bio" : undefined}
                onFocus={e => { if (e.target.matches(":focus-visible")) show(true); }}
                onClick={() => show(true)} onBlur={() => show(false)}
                onKeyDown={e => { if (e.key === "Escape") show(false); }}>
                <Avatar person={peer} online={!blocked && online[peer.id]} />
                <span className="grow">
              <strong>{chatName}{thread.disappearingSeconds ? " · 24h" : ""}</strong>
              <small>
                {blocked ? "@" + peer.username : !connected
                  ? "Reconnecting…"
                  : typing
                    ? "Typing…"
                    : online[peer.id]
                      ? "Online"
                      : "@" + peer.username}
              </small>
                </span>
              </button>
              {showProfile && <div className="bio-popover" id="chat-bio" role="tooltip">
                <div className="profile-card">
                  <small>{peer.nickname && peer.displayName + " · "}@{peer.username}</small>
                  <p>{bioError ? "Couldn’t load bio." : !profile ? "Loading bio…" : profile.bio?.trim() || "No bio yet."}</p>
                </div>
              </div>}
            </div>
            <ChatSettings thread={thread} refresh={refresh} peer={peer} path={path} onSaved={(updated) => {
              setRenamed({ thread, peer: updated });
              refresh();
            }} />
          </>
        )}
      </header>
      <div
        className="history"
        ref={list}
        onScroll={(e) => {
          const el = e.currentTarget;
          bottom.current =
            el.scrollHeight - el.scrollTop - el.clientHeight < 52;
          seen();
        }}
      >
        {settingNotice && <div className="day" role="status">{settingNotice}</div>}
        <Notice error={error || problemText} />
        {error || problemText ? (
          <button
            className="btn btn-light mx-auto"
            onClick={() => retry((n) => n + 1)}
          >
            Refresh chat
          </button>
        ) : !loaded || !peer ? (
          <Loading />
        ) : (
          !rows.length && (
            <Empty title="Say hello">
              Send your first message to {chatName}.
            </Empty>
          )
        )}
        {more && (
          <button
            className="btn btn-light mx-auto"
            disabled={busy}
            onClick={older}
          >
            Earlier messages
          </button>
        )}
        {rows.map((m, i) => {
          const date = new Date(m.createdAt),
            mine = m.senderId === user.id;
          return (
            <div className="message" key={m.id}>
              {(!i ||
                date.toDateString() !==
                  new Date(rows[i - 1].createdAt).toDateString()) && (
                <div className="day">
                  {date.toLocaleDateString([], {
                    month: "short",
                    day: "numeric",
                    year: "numeric",
                  })}
                </div>
              )}
              <div className={"bubble " + (mine ? "mine" : "")}>
                {m.deletedAt ? <em>{mine ? "You deleted this message." : "This message was deleted."}</em>
                  : m.mediaId ? <Attachment item={m} /> : m.content}
                <span className="time">
                  {m.expiresAt && <span title={"Disappears " + new Date(m.expiresAt).toLocaleString()}>24h</span>}
                  {m.editedAt && "Edited "}
                  {clock(m.createdAt)}
                  <MessageActions message={m} mine={mine} path={path} blocked={blocked} refresh={refresh} />
                  {mine && !m.deletedAt && m.status && (
                    <span
                      title={m.status}
                      aria-label={m.status}
                      className={m.status}
                    >
                      {m.status === "SENT" ? (
                        <Check size={14} />
                      ) : (
                        <CheckCheck size={16} />
                      )}
                    </span>
                  )}
                </span>
              </div>
            </div>
          );
        })}
      </div>
      {blocked ? <div className="p-3 text-center" role="status">
        {thread.blockedByMe ? "You blocked this user. Open chat settings to unblock." : "This user has blocked you."}
      </div> : <form className="composer" onSubmit={submit}>
        {peer && (
          <Upload
            id={id}
            onError={warn}
            onSent={(message) => {
              bottom.current = true;
              add([{ ...message, senderId: user.id }]);
              refresh();
            }}
          />
        )}
        <textarea
          value={draft}
          rows={1}
          aria-label="Message"
          placeholder={sending ? "Sending…" : "Write a message…"}
          maxLength={4000}
          disabled={!!sending || !peer}
          onChange={(e) => change(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === "Enter" && !e.shiftKey && !e.nativeEvent.isComposing)
              submit(e);
          }}
        />
        <button
          className="btn btn-primary send"
          aria-label="Send message"
          disabled={!connected || !draft.trim() || !!sending}
        >
          <Send size={19} />
        </button>
      </form>}
    </div>
  );
}
