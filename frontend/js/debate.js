const debateId = new URLSearchParams(location.search).get("id");
let debateData = null;
let timerHandle = null;

async function requireLogin() {
  try { await api("/auth/current"); return true; } catch (_) { location.href="login.html"; return false; }
}

async function loadDebate() {
  if (!debateId) { document.getElementById("debateTopic").textContent="Debate not found."; return; }
  try {
    const debates = await api("/debates");
    debateData = debates.find(item => item.id == debateId);
    if (!debateData) throw new Error("Debate not found.");
    document.getElementById("debateTopic").textContent = debateData.title;
    document.getElementById("debateCategory").textContent = debateData.category;
    const status = document.getElementById("debateStatus");
    status.textContent = debateData.status;
    status.classList.remove("status-live", "status-upcoming", "status-finished");
    const statusClass = {
      LIVE: "status-live",
      UPCOMING: "status-upcoming",
      FINISHED: "status-finished"
    }[debateData.status];
    if (statusClass) status.classList.add(statusClass);
    await loadArguments();
  } catch (error) { document.getElementById("argumentMessage").textContent = error.message; }
}

async function loadArguments() {
  try {
    const argumentsList = await api("/debates/" + debateId + "/arguments");
    const forContainer = document.getElementById("forArguments");
    const againstContainer = document.getElementById("againstArguments");
    if (!argumentsList.length) { forContainer.innerHTML='<div class="empty">No arguments yet.</div>'; againstContainer.innerHTML='<div class="empty">No arguments yet.</div>'; return; }
    forContainer.innerHTML = "";
    againstContainer.innerHTML = "";
    argumentsList.forEach(argument => {
      const card = document.createElement("article");
      card.className = "argument";
      card.innerHTML = `<div class="argument-meta"><strong>${escapeHtml(argument.name)}</strong><span>${new Date(argument.createdAt).toLocaleTimeString()}</span></div><p class="argument-text">${escapeHtml(argument.content)}</p><div class="argument-actions"><button class="text-button" onclick="supportArgument(${argument.id})">↑ Support ${argument.supportCount}</button><button class="text-button" onclick="showReply(${argument.id})">Reply</button></div><div id="reply-${argument.id}"></div>`;
      (argument.side === "FOR" ? forContainer : againstContainer).appendChild(card);
    });
  } catch (error) { document.getElementById("argumentMessage").textContent = error.message; }
}

function showReply(argumentId) {
  const box = document.getElementById("reply-" + argumentId);
  box.innerHTML = `<textarea class="input" id="replyText-${argumentId}" placeholder="Write a reply..." style="margin-top:12px"></textarea><button class="btn btn-secondary" style="margin-top:8px" onclick="postReply(${argumentId})">Post Reply</button>`;
}

async function postReply(argumentId) {
  const text = document.getElementById("replyText-" + argumentId).value.trim();
  if (!text) { alert("Please enter a reply."); return; }
  try { await api("/debates/" + debateId + "/replies", {method:"POST",body:JSON.stringify({argumentId,content:text,anonymous:false})}); await loadArguments(); } catch(error){alert(error.message);}
}

async function supportArgument(argumentId) {
  try {
    await api("/debates/0/arguments/" + argumentId + "/support", {method:"POST",body:"{}"});
    await loadArguments();
  } catch(error) { alert(error.message); }
}

async function startDebate() {
  try { await api("/debates/" + debateId + "/start",{method:"POST",body:"{}"}); await loadDebate(); } catch(error){document.getElementById("argumentMessage").textContent=error.message;}
}

async function endDebate() {
  try { await api("/debates/" + debateId + "/end",{method:"POST",body:"{}"}); await loadDebate(); } catch(error){document.getElementById("argumentMessage").textContent=error.message;}
}

const argumentForm = document.getElementById("argumentForm");
if (argumentForm) argumentForm.addEventListener("submit", async event => {
  event.preventDefault();
  const side = document.getElementById("argumentSide").value;
  const content = document.getElementById("argumentText").value.trim();
  const anonymous = document.getElementById("anonymousMode").checked;
  const message = document.getElementById("argumentMessage");
  if (!side) { message.textContent="Please select FOR or AGAINST."; return; }
  if (!content) { message.textContent="Please enter an argument."; return; }
  const button = argumentForm.querySelector("button");
  setLoading(button,true);
  try { await api("/debates/" + debateId + "/arguments",{method:"POST",body:JSON.stringify({side,content,anonymous})}); document.getElementById("argumentText").value=""; await loadArguments(); message.textContent=""; } catch(error){message.textContent=error.message;} finally{setLoading(button,false);}
});

function startTimer() {
  clearInterval(timerHandle);
  timerHandle=setInterval(async ()=>{
    if (!debateData) return;
    const timer = document.getElementById("debateTimer");
    if (!debateData.endsAt) {
      timer.textContent="--:--";
      timer.classList.remove("timer-warning", "timer-finished");
      return;
    }
    const remaining=Math.max(0,Math.floor((new Date(debateData.endsAt).getTime()-Date.now())/1000));
    const minutes=Math.floor(remaining/60).toString().padStart(2,"0");
    const seconds=(remaining%60).toString().padStart(2,"0");
    timer.textContent=minutes+":"+seconds;
    timer.classList.toggle("timer-warning", remaining > 0 && remaining <= 30);
    timer.classList.toggle("timer-finished", remaining === 0);
    if(remaining===0){
      clearInterval(timerHandle);
      const status = document.getElementById("debateStatus");
      status.textContent="FINISHED";
      status.classList.remove("status-live", "status-upcoming");
      status.classList.add("status-finished");
      document.getElementById("argumentForm").style.display="none";
      await endDebate();
    }
  },1000);
}

requireLogin().then(ok=>{if(ok){loadDebate().then(startTimer);}});
