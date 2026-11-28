async function loadDashboard() {
  try {
    const current = await api("/auth/current");
    document.getElementById("welcomeName").textContent = "Welcome, " + current.user.fullName;
  } catch (_) { location.href="login.html"; return; }
  try {
    const debates = await api("/debates");
    document.getElementById("activeCount").textContent = debates.filter(d=>d.status==="LIVE").length;
    document.getElementById("completedCount").textContent = debates.filter(d=>d.status==="FINISHED").length;
    document.getElementById("totalCount").textContent = debates.length;
    const recent=document.getElementById("recentDebates");
    if(!debates.length){recent.innerHTML='<div class="empty">No debate activity yet.</div>';return;}
    recent.innerHTML=debates.slice(0,5).map(d=>`<article class="card" style="margin-bottom:12px"><h3>${escapeHtml(d.title)}</h3><p>${escapeHtml(d.category)} • ${escapeHtml(d.status)}</p><a class="text-button" href="debate.html?id=${d.id}">Open debate</a></article>`).join("");
  } catch(error){document.getElementById("recentDebates").innerHTML=`<div class="empty">${escapeHtml(error.message)}</div>`;}
}
loadDashboard();
