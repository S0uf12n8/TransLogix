-- Runs once, when the MySQL container starts on an empty volume (docker-entrypoint-initdb.d).
-- translogix_db holds the app's data; translogix_test is emptied by every JDBC test run (BaseDeTest).
-- Existing volume: run the same two statements once as root (see CONTRIBUTING.md, section Database).
CREATE DATABASE IF NOT EXISTS translogix_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
GRANT ALL PRIVILEGES ON translogix_test.* TO 'translogix_user'@'%';
