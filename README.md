# Debate Spot

Debate Spot is a responsive online debate and discussion platform built with HTML, CSS, vanilla JavaScript, Java, and MySQL.

## Features

- Registration and login with PBKDF2 password hashing
- Topic search and category filtering
- Debate rooms with FOR and AGAINST sides
- Arguments, replies, anonymous posts, and support
- Server-authoritative debate timers
- Dashboard debate activity
- Database-backed AI summary integration
- Graceful AI configuration fallback

## Requirements

- Windows 10 or 11
- Java JDK 17 or newer
- Apache Maven 3.9 or newer
- MySQL 8.0
- Python 3 for the optional static frontend server
- VS Code

## Folder structure

```text
DebateSpot/
├── frontend/
├── backend/
│   ├── src/main/java/com/debatespot/
│   └── config/
├── database/
└── README.md
```

## Database setup

1. Install MySQL and start the MySQL server.
2. Open MySQL shell or Workbench.
3. Run:

```sql
SOURCE C:/Users/Aarushi/debatespot/database/database.sql;
```

Or run the file from PowerShell:

```powershell
Get-Content database/database.sql -Raw | mysql -u root -p
```

If your `users` table already exists from an earlier version, add the username column once before restarting the backend:

```sql
ALTER TABLE users ADD COLUMN username VARCHAR(50) NULL UNIQUE;
```

Existing accounts keep working; new registrations will require a unique username.

Create a dedicated account if desired:

```sql
CREATE USER 'debate_spot'@'localhost' IDENTIFIED BY 'choose_a_strong_password';
GRANT ALL PRIVILEGES ON debate_spot.* TO 'debate_spot'@'localhost';
FLUSH PRIVILEGES;
```

## Configure the backend

Copy `backend/config/application.properties.example` to `backend/config/application.properties`. Set the MySQL password in the backend process environment as `DB_PASSWORD`; the password is not stored in the repository or sent to the frontend. Keep `application.properties` private; it is ignored by Git.

```properties
db.url=jdbc:mysql://localhost:3306/debate_spot?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC
db.username=root
db.password=${DB_PASSWORD}
server.port=8080
```

In PowerShell, set the variable in the terminal used to start the backend:

```powershell
$env:DB_PASSWORD = "YOUR_MYSQL_PASSWORD"
```

## Run the backend

Open PowerShell in `backend` and run:

```powershell
.\mvnw.cmd package
.\mvnw.cmd spring-boot:run
```

The Spring Boot API runs at `http://localhost:8080`. The application entry point is `com.debatespot.DebateSpotApplication`.

## Run the frontend

Open a second PowerShell terminal in `frontend`:

```powershell
python -m http.server 5500
```

Open `http://localhost:5500`.

## Configure AI

AI summaries work without an external API key: the backend locally extracts the FOR/AGAINST points, repeated themes, and a balanced conclusion from the debate topic, arguments, and replies. An OpenAI key remains optional if you want to use the external summary service.

```powershell
$env:OPENAI_API_KEY = "YOUR_OPENAI_API_KEY"
```

When configured, the backend uses `https://api.openai.com/v1/chat/completions` and `gpt-4o-mini`. Never put the key in frontend code or commit it to a properties file.

## Testing checklist

- Register a new account and confirm the user appears in MySQL.
- Log in and log out.
- Search and filter topics.
- Create, join, and start a debate.
- Post FOR and AGAINST arguments.
- Enable anonymous mode.
- Add a reply and support an argument.
- Verify arguments stop after the server timer expires.
- Generate a summary with and without an AI key.
- Test invalid form values and unauthorized API calls.
- Resize the browser to mobile width.

## Common errors

- **Access denied for user:** Check the MySQL username and password in `application.properties`.
- **Unknown database:** Run `database/database.sql`.
- **Port already in use:** Change `server.port` and `API_BASE` in `frontend/js/main.js` if necessary.
- **Cannot connect to server:** Start the Java backend before opening the frontend.
- **CORS error:** Open the frontend at `http://localhost:5500`.

## Known limitations

- Sessions are held in backend memory and reset when the server restarts.
- This project is designed for local development rather than production deployment.
- External AI output requires an optional configured API key and network access; summaries also work locally without one.
- The dashboard statistics are database-backed where available, but argument/reply totals should be extended from dedicated user queries before production use.
