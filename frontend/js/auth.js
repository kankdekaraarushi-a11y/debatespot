const registerForm = document.getElementById("registerForm");
if (registerForm) registerForm.addEventListener("submit", async event => {
  event.preventDefault();
  const message = document.getElementById("registerMessage");
  const username = document.getElementById("username").value.trim();
  const fullName = document.getElementById("fullName").value.trim();
  const email = document.getElementById("email").value.trim();
  const password = document.getElementById("password").value;
  const confirmPassword = document.getElementById("confirmPassword").value;
  if (!username || !fullName || !email || !password || !confirmPassword) { message.textContent = "All fields are required."; return; }
  if (username.length > 50) { message.textContent = "Username must be 50 characters or fewer."; return; }
  if (fullName.length > 100) { message.textContent = "Full name must be 100 characters or fewer."; return; }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) { message.textContent = "Invalid email format."; return; }
  if (password.length < 8) { message.textContent = "Password must be at least 8 characters."; return; }
  if (password !== confirmPassword) { message.textContent = "Passwords do not match."; return; }
  const button = registerForm.querySelector("button");
  setLoading(button,true); message.textContent = "";
  try {
    const data = await api("/auth/register", { method:"POST", body:JSON.stringify({username,full_name:fullName,email,password}) });
    message.textContent = data.message || "Account created successfully.";
    setTimeout(() => { location.href = "dashboard.html"; }, 800);
  } catch (error) { message.textContent = error.message; }
  finally { setLoading(button,false); }
});

const loginForm = document.getElementById("loginForm");
if (loginForm) loginForm.addEventListener("submit", async event => {
  event.preventDefault();
  const message = document.getElementById("loginMessage");
  const email = document.getElementById("email").value.trim();
  const password = document.getElementById("password").value;
  if (!email || !password) { message.textContent = "Email and password are required."; return; }
  const button = loginForm.querySelector("button");
  setLoading(button,true); message.textContent = "";
  try {
    await api("/auth/login", { method:"POST", body:JSON.stringify({email,password}) });
    location.href = "dashboard.html";
  } catch (error) { message.textContent = error.message; }
  finally { setLoading(button,false); }
});
