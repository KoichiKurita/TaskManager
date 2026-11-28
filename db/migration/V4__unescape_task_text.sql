-- V4__unescape_task_text.sql
-- タスク名・タスク内容を、エスケープした形から、入力のままの形に戻す（#78）
--
-- 以前のアプリは、保存の前にHTML特殊文字をエスケープしていた（& → &amp;、< → &lt; など）。
-- 画面に出すときも <c:out> でエスケープするため、二重にエスケープされて表示が崩れていた。
-- アプリを「入力のまま保存し、出すときだけエスケープする」形に変えたので、保存済みのデータも元に戻す。
--
-- 戻し方：エスケープの逆を、逆の順番で行う（' " > < を先に戻し、& を最後に戻す）
--   例：入力「&lt;」は「&amp;lt;」で保存されている → 先に &lt; を探しても見つからず、最後に &amp; → & で「&lt;」に戻る
--
-- 2回実行すると、データを壊してしまう（「&amp;」と入力した人のデータが「&」になる）。
-- そこで、実行した記録を schema_migrations に残し、2回目は記録の INSERT で失敗して止まるようにする。
-- （mysql コマンドはエラーで止まり、トランザクションはコミットされないので、UPDATE は行われない）
--
-- 本番：新しいアプリのデプロイが終わったら、すぐに1回だけ実行する（実行の前に、DBのバックアップを取る）
--   mysql links_prog_exercise < V4__unescape_task_text.sql
-- ローカル（作成済みのDB）：
--   docker compose exec -T db mysql -u root -prootpass links_prog_exercise < db/migration/V4__unescape_task_text.sql

-- 実行した記録（これから先のマイグレーションでも使う）
CREATE TABLE IF NOT EXISTS schema_migrations (
	version    VARCHAR(50) NOT NULL PRIMARY KEY COMMENT 'マイグレーションのファイル名の先頭（V4 など）',
	applied_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '実行した日時'
);

START TRANSACTION;

-- 2回目は、ここで「Duplicate entry 'V4'」のエラーになって止まる
INSERT INTO schema_migrations (version) VALUES ('V4');

UPDATE tasks SET
	title = REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(title,
		'&#39;', ''''), '&quot;', '"'), '&gt;', '>'), '&lt;', '<'), '&amp;', '&'),
	contents = REPLACE(REPLACE(REPLACE(REPLACE(REPLACE(contents,
		'&#39;', ''''), '&quot;', '"'), '&gt;', '>'), '&lt;', '<'), '&amp;', '&');

COMMIT;
