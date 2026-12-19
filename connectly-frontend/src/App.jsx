import { useState, useEffect } from "react";
import { Routes, Route, Link, Navigate, useLocation } from "react-router-dom";
import Workspace from "./Workspace";
import { ArrowRight, Eye, EyeOff, LockKeyhole } from "lucide-react";
import { Brand, Art } from "./Brand";
import { api, login, problem, onSignOut } from "./api";

function Auth({ register, onLogin }) {
  const [visible, toggle] = useState(false),
    [busy, setBusy] = useState(false),
    [error, setError] = useState("");
  async function submit(e) {
    e.preventDefault();
    const values = Object.fromEntries(new FormData(e.currentTarget));
    if (new TextEncoder().encode(values.password).length > 72) {
      setError("Password must be at most 72 UTF-8 bytes.");
      return;
    }
    setBusy(true);
    setError("");
    try {
      if (register) await api.post("/auth/register", values);
      onLogin(
        await login({ username: values.username, password: values.password }),
      );
    } catch (e) {
      setError(problem(e));
    } finally {
      setBusy(false);
    }
  }
  return (
    <main className="auth">
      <section className="intro">
        <Brand />
        <div>
          <Art />
          <h1>
            Good conversations
            <br />
            start here<span>.</span>
          </h1>
          <p>Find your people. Share a moment. Stay close.</p>
        </div>
        <small>
          <LockKeyhole size={15} /> Private, one-to-one messaging
        </small>
      </section>
      <section className="entry">
        <form onSubmit={submit}>
          <div className="compact">
            <Brand />
            <Art />
          </div>
          <h2>{register ? "Create your account" : "Welcome back"}</h2>
          <p>
            {register
              ? "Choose a username your friends can find."
              : "Sign in to continue your conversations."}
          </p>
          {error && (
            <div role="alert" className="alert alert-danger">
              {error}
            </div>
          )}
          <label>
            Username
            <input
              className="form-control"
              required
              name="username"
              autoComplete="username"
              placeholder="Your username"
              maxLength={30}
              pattern={register ? "[a-z0-9_]{3,30}" : undefined}
            />
          </label>
          {register && (
            <>
              <small>3–30 lowercase letters, numbers or underscores</small>
              <label>
                Email
                <input
                  type="email"
                  name="email"
                  required
                  autoComplete="email"
                  className="form-control"
                  placeholder="you@example.com"
                />
              </label>
            </>
          )}
          <label htmlFor="password">Password</label>
          <div className="password">
            <input
              id="password"
              className="form-control"
              required
              name="password"
              type={visible ? "text" : "password"}
              autoComplete={register ? "new-password" : "current-password"}
              minLength={8}
              maxLength={72}
              placeholder={register ? "At least 8 characters" : "Your password"}
            />
            <button
              type="button"
              className="icon"
              aria-label={visible ? "Hide password" : "Show password"}
              onClick={() => toggle(!visible)}
            >
              {visible ? <EyeOff /> : <Eye />}
            </button>
          </div>
          <button disabled={busy} className="btn btn-primary w-100 my-4">
            {busy ? "Please wait…" : register ? "Create account" : "Sign in"}{" "}
            <ArrowRight size={18} />
          </button>
          <div className="text-center">
            {register ? "Already have an account?" : "New to Connectly?"}{" "}
            <Link to={register ? "/login" : "/register"}>
              {register ? "Sign in" : "Create an account"}
            </Link>
          </div>
        </form>
      </section>
    </main>
  );
}
export default function App() {
  const [user, setUser] = useState(null);
  const location = useLocation();
  useEffect(() => onSignOut(() => setUser(null)), []);
  const auth = (register) =>
    user ? (
      <Navigate replace to={location.state?.from || "/"} />
    ) : (
      <Auth key={String(register)} register={register} onLogin={setUser} />
    );
  return (
    <Routes>
      <Route path="/login" element={auth(false)} />
      <Route path="/register" element={auth(true)} />
      <Route
        path="/*"
        element={
          user ? (
            <Workspace user={user} setUser={setUser} />
          ) : (
            <Navigate to="/login" replace state={{ from: location.pathname }} />
          )
        }
      />
    </Routes>
  );
}
