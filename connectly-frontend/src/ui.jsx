import { useState, useEffect } from "react";
import { Search, MessageCircleDashed } from "lucide-react";
import { api, problem } from "./api";
export function Avatar({ person, online }) {
  const name = person.nickname || person.displayName || person.username;
  return (
    <span className={"avatar tint" + (person.id % 5)} aria-hidden="true">
      {name.slice(0, 2).toUpperCase()}
      {online && <i />}
    </span>
  );
}
export function Finder({ value, change, placeholder }) {
  return (
    <label className="finder">
      <Search size={18} />
      <input
        type="search"
        maxLength={30}
        value={value}
        onChange={(e) => change(e.target.value)}
        placeholder={placeholder}
        aria-label={placeholder}
      />
    </label>
  );
}
export function useData(path, rev = 0, delay = 0) {
  const [state, set] = useState({});
  useEffect(() => {
    if (!path) {
      set({});
      return;
    }
    const controller = new AbortController();
    const timer = setTimeout(async () => {
      try {
        const { data } = await api.get(path, { signal: controller.signal });
        if (!controller.signal.aborted) set({ path, data });
      } catch (e) {
        if (!controller.signal.aborted) set({ path, error: problem(e) });
      }
    }, delay);
    return () => {
      controller.abort();
      clearTimeout(timer);
    };
  }, [path, rev, delay]);
  return state.path === path ? state : {};
}
export function Loading() {
  return (
    <div className="empty" role="status">
      <span className="spinner-border spinner-border-sm" />
      <span>Loading…</span>
    </div>
  );
}
export function Empty({ title, children }) {
  return (
    <div className="empty">
      <MessageCircleDashed size={34} />
      <strong>{title}</strong>
      <p>{children}</p>
    </div>
  );
}
export function Notice({ error }) {
  return (
    error && (
      <div className="alert alert-danger" role="alert">
        {error}
      </div>
    )
  );
}
