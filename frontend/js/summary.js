async function loadSummary() {
  const id=new URLSearchParams(location.search).get("id");
  const output=document.getElementById("summaryOutput");
  if(!id){output.innerHTML='<div class="empty">No debate selected.</div>';return;}
  try {
    const summary=await api("/debates/"+id+"/summary");
    renderSummary(summary);
  } catch(error){output.innerHTML=`<div class="empty">${escapeHtml(error.message)}</div>`;}
}
function renderSummary(summary){
  const output=document.getElementById("summaryOutput");
  const list=value=>Array.isArray(value)?value.map(item=>`<li>${escapeHtml(item)}</li>`).join(""):"";
  output.innerHTML=`${summary.configurationStatus?'<div class="tag">Configuration placeholder</div>':''}<article class="card"><h2>Main Discussion</h2><p>${escapeHtml(summary.mainDiscussion||"")}</p></article><div class="grid" style="grid-template-columns:1fr 1fr;margin-top:16px"><article class="card"><h3>Main Points FOR</h3><ul>${list(summary.forPoints)}</ul></article><article class="card"><h3>Main Points AGAINST</h3><ul>${list(summary.againstPoints)}</ul></article></div><article class="card" style="margin-top:16px"><h3>Common / Repeated Points</h3><ul>${list(summary.insights)}</ul></article><article class="card" style="margin-top:16px"><h3>Balanced Conclusion</h3><p>${escapeHtml(summary.overallSummary||summary.message||"")}</p></article>`;
}
async function generateSummary(){
  const id=new URLSearchParams(location.search).get("id");
  if(!id){document.getElementById("summaryOutput").innerHTML='<div class="empty">No debate selected.</div>';return;}
  const button=document.getElementById("generateSummary");
  setLoading(button,true);
  try{const summary=await api("/debates/"+id+"/summary",{method:"POST",body:"{}"});renderSummary(summary);}catch(error){document.getElementById("summaryOutput").innerHTML=`<div class="empty">${escapeHtml(error.message)}</div>`;}finally{setLoading(button,false);}
}
loadSummary();
