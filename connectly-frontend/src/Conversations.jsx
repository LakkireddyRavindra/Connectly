import ChatVisibility from "./ChatVisibility";
import { useState } from "react";
import { NavLink, Link } from "react-router-dom";
import { SquarePen, Image, Video } from "lucide-react";
import { Avatar, Finder, Notice, useData, Loading, Empty } from "./ui";
export const clock = (time) =>
  new Date(time).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
function stamp(time) {
  const date = new Date(time);
  return date.toDateString() === new Date().toDateString()
    ? clock(time)
    : date.toLocaleDateString([], { month: "short", day: "numeric" });
}
function Preview({ last, user }) {
  if (last?.messageType === "DELETED") return "Message deleted";
  if (!last) return "Start a conversation";
  return (
    <>
      {last.senderId === user.id ? "You: " : ""}
      {last.messageType === "IMAGE" ? (
        <>
          <Image size={15} /> Photo
        </>
      ) : last.messageType === "VIDEO" ? (
        <>
          <Video size={15} /> Video
        </>
      ) : (
        last.preview
      )}
    </>
  );
}
export default function Conversations({ user, rev, online, refresh }) {
  const [filter, setFilter] = useState("");
  const { data, error } = useData("/conversations", rev);
  const visible = data?.filter(({ peer }) =>
    [peer.nickname, peer.displayName, peer.username].join(" ")
      .toLowerCase()
      .includes(filter.trim().toLowerCase()),
  );
  return (
    <>
      <div className="d-flex justify-content-between align-items-center">
        <h2>Messages</h2>
        <Link className="icon" to="/search" aria-label="New conversation">
          <SquarePen />
        </Link>
      </div>
      <Finder
        value={filter}
        change={setFilter}
        placeholder="Search conversations"
      />
      <Notice error={error} />
      {!data && !error ? (
        <Loading />
      ) : (
        visible?.length === 0 && (
          <Empty title={filter ? "No matches" : "No conversations yet"}>
            {filter ? (
              "Try a different name."
            ) : (
              <Link to="/search">Find someone to chat with</Link>
            )}
          </Empty>
        )
      )}
      {visible?.map(
        ({ id, peer, disappearingSeconds, blockedMe, blockedByMe, lastMessage: last, unreadCount: count, createdAt }) => (
          <div key={id} className="chat-entry">
          <NavLink className="person thread" to={"/messages/" + id}>
            <Avatar person={peer} online={!blockedMe && !blockedByMe && online?.[peer.id]} />
            <div className="grow">
              <strong>{peer.nickname || peer.displayName}{disappearingSeconds ? " · 24h" : ""}</strong>
              <small className={count ? "unread" : ""}>
                <Preview last={last} user={user} />
              </small>
            </div>
            <div className="stamp">
              {stamp(last?.createdAt || createdAt)}
              {count > 0 && <b>{count}</b>}
            </div>
          </NavLink>
          <ChatVisibility id={id} peer={peer} refresh={refresh} />
          </div>
        ),
      )}
    </>
  );
}
