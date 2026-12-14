import { useState } from "react";
import { useNavigate } from "react-router-dom";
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
export function People() {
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
    0,
    250,
  );
  async function invite(id) {
    fail("");
    setStatus((old) => ({ ...old, [id]: "busy" }));
    try {
      await api.post("/chat-requests", { receiverId: id });
      setStatus((old) => ({ ...old, [id]: "sent" }));
    } catch (e) {
      fail(problem(e));
      setStatus((old) => ({ ...old, [id]: null }));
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
      <Notice error={error || failure} />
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
          <button
            className="btn btn-light"
            disabled={!!status[person.id]}
            onClick={() => invite(person.id)}
          >
            {status[person.id] === "sent" ? (
              <>
                <Check size={16} />
                Sent
              </>
            ) : (
              <>
                <UserPlus size={16} />
                Request
              </>
            )}
          </button>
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
function Request({ item, inbox, refresh }) {
  const [busy, setBusy] = useState(false),
    [error, fail] = useState("");
  const id = inbox ? item.senderId : item.receiverId;
  const { data: person } = useData("/users/" + id);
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
          refresh={refresh}
        />
      ))}
    </>
  );
}
