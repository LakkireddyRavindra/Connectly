import Chat from "./Chat";
import { useChatSocket } from "./socket";
import { useMatch, useNavigate } from "react-router-dom";
import Conversations from "./Conversations";
import { useReducer, useEffect } from "react";
import { Routes, Route, NavLink, Link } from "react-router-dom";
import { MessagesSquare, UsersRound, Inbox, LogOut } from "lucide-react";
import { Brand, Art } from "./Brand";
import { People, Requests } from "./People";
import Settings from "./Settings";
import Profile from "./Profile";
import { logout } from "./api";

export default function Workspace({ user, setUser }) {
  const [rev, refresh] = useReducer((n) => n + 1, 0);
  const id = Number(useMatch("/messages/:id")?.params.id);
  const socket = useChatSocket(refresh, id);
  const navigate = useNavigate();
  useEffect(() => {
    const poll = setInterval(() => {
      if (!document.hidden) refresh();
    }, 15000);
    window.addEventListener("focus", refresh);
    return () => {
      clearInterval(poll);
      window.removeEventListener("focus", refresh);
    };
  }, []);
  return (
    <main className={"workspace " + (id ? "active-room" : "")}>
      <nav>
        <Brand />
        {[
          ["/", MessagesSquare, "Messages"],
          ["/search", UsersRound, "Find people"],
          ["/requests", Inbox, "Requests"],
        ].map(([path, Icon, label]) => (
          <NavLink
            key={path}
            className={({ isActive }) =>
              isActive ||
              (path === "/" && location.pathname.startsWith("/messages/"))
                ? "active"
                : ""
            }
            to={path}
            title={label}
            aria-label={label}
          >
            <Icon size={23} />
          </NavLink>
        ))}
        <Settings rev={rev} refresh={refresh} />
        <Profile user={user} onSave={(updated) => {
          setUser((current) => current?.id === updated.id ? updated : current);
          refresh();
        }} />
        <button
          aria-label="Sign out"
          title="Sign out"
          onClick={() => {
            logout();
            navigate("/login", { replace: true });
          }}
        >
          <LogOut size={21} />
        </button>
      </nav>
      <aside>
        {!socket.connected && (
          <small className="connection" role="status">
            Connecting to chat…
          </small>
        )}
        <Routes>
          <Route path="search" element={<People rev={rev} refresh={refresh} />} />
          <Route
            path="requests"
            element={<Requests rev={rev} refresh={refresh} />}
          />
          <Route
            path="*"
            element={
              <Conversations refresh={refresh} online={socket.online} user={user} rev={rev} />
            }
          />
        </Routes>
      </aside>
      <section className="room">
        {socket.failure && (
          <button
            role="alert"
            className="toast-error"
            onClick={() => socket.fail("")}
          >
            {socket.failure} ×
          </button>
        )}
        {id ? (
          <Chat
            key={id}
            rev={rev}
            id={id}
            user={user}
            socket={socket}
            refresh={refresh}
          />
        ) : (
          <Welcome user={user} />
        )}
      </section>
    </main>
  );
}
function Welcome({ user }) {
  return (
    <div className="welcome">
      <Art />
      <h2>Hi, {user.displayName}</h2>
      <p>Pick a conversation or find someone to chat with.</p>
      <Link className="btn btn-primary" to="/search">
        <UsersRound size={18} />
        Find people
      </Link>
    </div>
  );
}
