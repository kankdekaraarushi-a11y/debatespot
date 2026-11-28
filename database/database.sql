CREATE DATABASE IF NOT EXISTS debate_spot
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE debate_spot;

CREATE TABLE IF NOT EXISTS users (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(50) NOT NULL UNIQUE,
  full_name VARCHAR(100) NOT NULL,
  email VARCHAR(191) NOT NULL UNIQUE,
  password_hash VARCHAR(255) NOT NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS topics (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  title VARCHAR(200) NOT NULL,
  category VARCHAR(50) NOT NULL,
  description TEXT NOT NULL,
  duration_minutes INT UNSIGNED NOT NULL DEFAULT 10,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  INDEX idx_topic_category (category),
  FULLTEXT INDEX idx_topic_search (title, description)
);

CREATE TABLE IF NOT EXISTS debates (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  topic_id BIGINT UNSIGNED NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'UPCOMING',
  started_at DATETIME NULL,
  ends_at DATETIME NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_debate_topic FOREIGN KEY (topic_id) REFERENCES topics(id),
  INDEX idx_debate_status (status)
);

CREATE TABLE IF NOT EXISTS debate_participants (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  debate_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  side VARCHAR(10) NOT NULL,
  joined_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY uq_participant (debate_id, user_id),
  CONSTRAINT fk_participant_debate FOREIGN KEY (debate_id) REFERENCES debates(id),
  CONSTRAINT fk_participant_user FOREIGN KEY (user_id) REFERENCES users(id)
);

CREATE TABLE IF NOT EXISTS arguments (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  debate_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  side VARCHAR(10) NOT NULL,
  content TEXT NOT NULL,
  anonymous BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_argument_debate FOREIGN KEY (debate_id) REFERENCES debates(id),
  CONSTRAINT fk_argument_user FOREIGN KEY (user_id) REFERENCES users(id),
  INDEX idx_argument_debate (debate_id)
);

CREATE TABLE IF NOT EXISTS replies (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  argument_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  content TEXT NOT NULL,
  anonymous BOOLEAN NOT NULL DEFAULT FALSE,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_reply_argument FOREIGN KEY (argument_id) REFERENCES arguments(id),
  CONSTRAINT fk_reply_user FOREIGN KEY (user_id) REFERENCES users(id),
  INDEX idx_reply_argument (argument_id)
);

CREATE TABLE IF NOT EXISTS ai_summaries (
  id BIGINT UNSIGNED AUTO_INCREMENT PRIMARY KEY,
  debate_id BIGINT UNSIGNED NOT NULL UNIQUE,
  summary_json JSON NOT NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_summary_debate FOREIGN KEY (debate_id) REFERENCES debates(id)
);

CREATE TABLE IF NOT EXISTS argument_support (
  argument_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  PRIMARY KEY (argument_id, user_id),
  CONSTRAINT fk_support_argument FOREIGN KEY (argument_id) REFERENCES arguments(id),
  CONSTRAINT fk_support_user FOREIGN KEY (user_id) REFERENCES users(id)
);

INSERT IGNORE INTO topics (title, category, description, duration_minutes) VALUES
('Should artificial intelligence replace repetitive jobs?', 'Technology', 'Discuss whether automation should transform or replace repetitive employment.', 10),
('Is online learning as effective as classroom learning?', 'Education', 'Compare access, engagement, and outcomes of online and in-person education.', 10),
('Should social media require age verification?', 'Social Media', 'Debate identity checks and their effects on safety, privacy, and access.', 10),
('Are electric vehicles better for the environment?', 'Environment', 'Consider emissions, batteries, manufacturing, and long-term sustainability.', 10),
('Should governments fund space exploration?', 'Science', 'Discuss public investment in space research versus other priorities.', 10),
('Can algorithms make fair decisions?', 'Society', 'Explore bias, transparency, accountability, and human oversight.', 10);
