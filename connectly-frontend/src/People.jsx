import { useEffect, useMemo, useState } from "react";
import { remainingTime } from "./cooldown.js";
import { Link, useNavigate } from "react-router-dom";
import { Check, UserPlus } from "lucide-react";
import { api, problem } from "./api";
import { Avatar, Finder, useData, Notice, Loading, Empty } from "./ui";

function Person({ person, children }) {
  return (
    <article className="person">
      <Avatar person={person} />
      <div className="grow">
        <strong>{person.displayName}</strong>
        <small>@{person.username}</small>
      </div>
      {children}
    </article>
  );
}
function InviteButton({ request, busy, invite }) {
  const [now, setNow] = useState(Date.now);
  const remaining = remainingTime(request?.retryAt, now);
  const waiting = Boolean(remaining);
  useEffect(() => {
    if (!waiting) return;
    const timer = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(timer);
  }, [waiting]);
  const pending = request?.status === "PENDING";
  return (
    <button className="btn btn-light" disabled={busy || pending || waiting} onClick={invite}>
      {waiting ? (
        <span style={{ fontVariantNumeric: "tabular-nums" }}>Retry in {remaining}</span>
      ) : pending ? (
        <><Check size={16} /> Sent</>
      ) : (
        <><UserPlus size={16} /> {busy ? "Sending…" : "Request"}</>
      )}
    </button>
  );
}

export function People({ rev, refresh }) {
  const [q, query] = useState(""),
    [page, setPage] = useState(0),
    [status, setStatus] = useState({}),
    [failure, fail] = useState("");
  const { data, error } = useData(
    q.trim()
      ? "/users/search?q=" +
          encodeURIComponent(q.trim()) +
          "&page=" +
          page +
          "&size=12"
      : null,
    rev,
    250,
  );
  const { data: sent, error: sentError } = useData("/chat-requests/sent", rev);
  const { data: chats, error: chatError } = useData("/conversations/connections", rev);
  const chatByPeer = useMemo(
    () => new Map(chats?.map(({ peerId, id }) => [peerId, id])),
    [chats],
  );
  const latest = useMemo(() => {
    const byPerson = new Map();
    // The sent endpoint returns newest first.
    for (const item of sent || []) {
      if (!byPerson.has(item.receiverId)) byPerson.set(item.receiverId, item);
    }
    return byPerson;
  }, [sent]);
  async function invite(id) {
    fail("");
    setStatus((old) => ({ ...old, [id]: "busy" }));
    try {
      const { data: item } = await api.post("/chat-requests", { receiverId: id });
      setStatus((old) => ({ ...old, [id]: item }));
    } catch (e) {
      fail(problem(e));
      setStatus((old) => ({ ...old, [id]: null }));
    } finally {
      refresh();
    }
  }
  return (
    <>
      <h2>Find people</h2>
      <Finder
        value={q}
        change={(s) => {
          query(s);
          setPage(0);
          fail("");
        }}
        placeholder="Search by username"
      />
      <Notice error={error || failure || sentError || chatError} />
      {!q.trim() ? (
        <Empty title="Find a friend">
          Enter all or part of their username.
        </Empty>
      ) : !data && !error ? (
        <Loading />
      ) : (
        data?.content.length === 0 && (
          <Empty title="No matches">Check the username and try again.</Empty>
        )
      )}
      {data?.content.map((person) => (
        <Person key={person.id} person={person}>
          {chatByPeer.has(person.id) ? (
            <Link className="btn btn-light" to={"/messages/" + chatByPeer.get(person.id)}>
              Open chat
            </Link>
          ) : !chats && !chatError ? (
            <span role="status">Loading…</span>
          ) : (
            <InviteButton
              busy={status[person.id] === "busy" || (!sent && !sentError)}
              request={status[person.id]?.id > (latest.get(person.id)?.id ?? 0)
                ? status[person.id] : latest.get(person.id)}
              invite={() => invite(person.id)}
            />
          )}
        </Person>
      ))}
      {data && (page > 0 || data.hasNext) && (
        <div className="d-flex justify-content-between">
          <button disabled={!page} onClick={() => setPage(page - 1)}>
            Previous
          </button>
          <button disabled={!data.hasNext} onClick={() => setPage(page + 1)}>
            Next
          </button>
        </div>
      )}
    </>
  );
}
function Request({ item, inbox, refresh, rev }) {
  const [busy, setBusy] = useState(false),
    [error, fail] = useState("");
  const id = inbox ? item.senderId : item.receiverId;
  const { data: person } = useData("/users/" + id, rev);
  const navigate = useNavigate();
  async function act(action) {
    setBusy(true);
    try {
      await api.post("/chat-requests/" + item.id + "/" + action);
      refresh();
      if (action === "accept") navigate("/");
    } catch (e) {
      fail(problem(e));
      setBusy(false);
    }
  }
  return (
    <div className="request">
      <Person person={person || { id, username: "user " + id }} />
      <Notice error={error} />
      <div className="d-flex gap-2">
        {(inbox ? ["accept", "reject"] : ["cancel"]).map((action) => (
          <button
            key={action}
            className={
              "btn text-capitalize " +
              (action === "accept" ? "btn-primary" : "btn-light")
            }
            disabled={busy}
            onClick={() => act(action)}
          >
            {action}
          </button>
        ))}
      </div>
    </div>
  );
}
export function Requests({ rev, refresh }) {
  const [tab, select] = useState("received");
  const { data, error } = useData("/chat-requests/" + tab, rev);
  const items = data?.filter((item) => item.status === "PENDING");
  return (
    <>
      <h2>Requests</h2>
      <div className="tabs">
        {["received", "sent"].map((name) => (
          <button
            key={name}
            aria-pressed={tab === name}
            onClick={() => select(name)}
          >
            {name}
          </button>
        ))}
      </div>
      <Notice error={error} />
      {!items && !error ? (
        <Loading />
      ) : (
        items?.length === 0 && (
          <Empty title="No pending requests">
            {tab === "sent"
              ? "Find people to start a conversation."
              : "New requests will appear here."}
          </Empty>
        )
      )}
      {items?.map((item) => (
        <Request
          key={item.id}
          item={item}
          inbox={tab === "received"}
          rev={rev}
          refresh={refresh}
        />
      ))}
    </>
  );
}
