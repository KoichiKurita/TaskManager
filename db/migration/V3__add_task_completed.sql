-- V3__add_task_completed.sql
-- タスクに「完了／未完了」の状態を追加する（#18）
--
-- completed：0 = 未完了、1 = 完了。既存のタスクは、すべて未完了（DEFAULT 0）になる
--
-- 本番：アプリのデプロイ「前」に、MySQLで1回だけ実行する
--   （列を追加しても、今のアプリは SELECT * で読んでいるので、そのまま動く）
--   mysql links_prog_exercise < V3__add_task_completed.sql
-- ローカル（作成済みのDB）：
--   docker compose exec -T db mysql -u root -prootpass links_prog_exercise < db/migration/V3__add_task_completed.sql
-- 2回実行すると「Duplicate column name」のエラーになる（列は増えない）

ALTER TABLE tasks
	ADD COLUMN completed TINYINT(1) NOT NULL DEFAULT 0 COMMENT '完了なら1、未完了なら0' AFTER priority;
