const grid = document.getElementById("topicsGrid");
const search = document.getElementById("topicSearch");
const category = document.getElementById("categoryFilter");

async function loadTopics() {
  if (!grid) return;
  grid.innerHTML = '<div class="empty">Loading topics...</div>';
  try {
    const params = new URLSearchParams();
    if (search && search.value.trim()) params.set("search", search.value.trim());
    if (category && category.value) params.set("category", category.value);
    const topics = await api("/topics?" + params.toString());
    if (!topics.length) { grid.innerHTML = '<div class="empty">No debate topics found.</div>'; return; }
    grid.innerHTML = topics.map(topic => `
      <article class="card topic-card">
        <span class="tag">${escapeHtml(topic.category)}</span>
        <h3>${escapeHtml(topic.title)}</h3>
        <p>${escapeHtml(topic.description)}</p>
        <div class="counts"><span>FOR <strong>${topic.forCount}</strong></span><span>AGAINST <strong>${topic.againstCount}</strong></span></div>
        <button class="btn btn-primary" onclick="joinTopic(${topic.id})">Join Debate</button>
      </article>`).join("");
  } catch (error) { grid.innerHTML = `<div class="empty">${escapeHtml(error.message)}</div>`; }
}

async function joinTopic(topicId) {
  try {
    const current = await api("/auth/current");
  } catch (_) { location.href = "login.html"; return; }
  try {
    const debate = await api("/debates", { method:"POST", body:JSON.stringify({topicId}) });
    location.href = "debate.html?id=" + debate.id;
  } catch (error) { alert(error.message); }
}

if (search) search.addEventListener("input", loadTopics);
if (category) category.addEventListener("change", loadTopics);
loadTopics();
