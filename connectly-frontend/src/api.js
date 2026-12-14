import axios from "axios";

const options = { baseURL: "/api", timeout: 15000 };
const auth = axios.create(options);
export const api = axios.create(options);
let session,
  generation = 0,
  pending;
const listeners = new Set();
export function onSignOut(fn) {
  listeners.add(fn);
  return () => listeners.delete(fn);
}
function clear() {
  generation++;
  session = null;
  pending = null;
  listeners.forEach((fn) => fn());
}
function remember(tokens) {
  session = { ...tokens, expires: Date.now() + tokens.expiresIn * 1000 };
}
export async function login(credentials) {
  const epoch = ++generation;
  const { data } = await auth.post("/auth/login", credentials);
  if (epoch !== generation) throw Error("Sign in cancelled");
  remember(data);
  try {
    return (await api.get("/users/me")).data;
  } catch (e) {
    logout();
    throw e;
  }
}
export function logout() {
  const token = session?.refreshToken;
  clear();
  if (token)
    return auth.post("/auth/logout", { refreshToken: token }).catch(() => {});
}
export async function access(force = false) {
  if (!session) throw Error("Sign in required");
  if (pending) return pending;
  if (!force && Date.now() < session.expires - 30000)
    return session.accessToken;
  const epoch = generation;
  pending = auth
    .post("/auth/refresh", { refreshToken: session.refreshToken })
    .then(({ data }) => {
      if (epoch !== generation) throw Error("Session changed");
      remember(data);
      return data.accessToken;
    })
    .catch((e) => {
      if (epoch === generation) clear();
      throw e;
    })
    .finally(() => {
      if (epoch === generation) pending = null;
    });
  return pending;
}
api.interceptors.request.use(async (config) => {
  if (config.url === "/auth/register") return config;
  if (config.epoch !== undefined && config.epoch !== generation)
    throw Error("Session changed");
  config.epoch = generation;
  config.headers.Authorization = "Bearer " + (await access());
  return config;
});
api.interceptors.response.use(
  (r) => r,
  async (error) => {
    const config = error.config;
    if (
      !session ||
      config?.epoch !== generation ||
      error.response?.status !== 401 ||
      config.retried
    )
      throw error;
    config.retried = true;
    if (config.headers.Authorization === "Bearer " + session.accessToken)
      await access(true);
    return api.request(config);
  },
);
export const problem = (e) =>
  e.response?.status === 413
    ? "File exceeds the upload limit."
    : e.response?.data?.message ||
      "Unable to reach Connectly. Please try again.";
