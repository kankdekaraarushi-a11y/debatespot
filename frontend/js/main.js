const API_BASE = "https://debatespot.onrender.com/api";

async function api(path, options = {}) {
  const response = await fetch(API_BASE + path, {
    ...options,
    headers: { "Content-Type": "application/json", ...(options.headers || {}) },
    credentials: "include"
  });
  let data = {};
  try { data = await response.json(); } catch (_) {}
  if (!response.ok) {
    throw new Error(data.error || data.message || `Request failed (${response.status}).`);
  }
  return data;
}

function setLoading(button, loading) {
  if (!button) return;
  button.classList.toggle("loading", loading);
  button.disabled = loading;
}

function escapeHtml(value) {
  const div = document.createElement("div");
  div.textContent = value == null ? "" : String(value);
  return div.innerHTML;
}

function initNavigation() {
  const menu = document.querySelector(".mobile-menu");
  const links = document.querySelector(".nav-links");
  if (menu && links) menu.addEventListener("click", () => links.classList.toggle("open"));
}

async function renderAuthNavigation() {
  const area = document.querySelector("[data-auth-links]");
  if (!area) return;
  try {
    const data = await api("/auth/current");
    if (data.user) area.innerHTML = `<a href="dashboard.html">Dashboard</a><a href="#" data-logout>Logout</a>`;
  } catch (_) {
    area.innerHTML = `<a href="login.html">Login</a><a class="btn btn-primary" href="register.html">Register</a>`;
  }
  const logout = area.querySelector("[data-logout]");
  if (logout) logout.addEventListener("click", async event => {
    event.preventDefault();
    await api("/auth/logout", { method:"POST" });
    location.href = "index.html";
  });
}

document.addEventListener("DOMContentLoaded", () => {
  initNavigation();
  renderAuthNavigation();
});
