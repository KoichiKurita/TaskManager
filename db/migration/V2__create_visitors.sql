-- V2__create_visitors.sql
-- 訪問者テーブルの作成（訪問者数カウントを「同一人物は1回」にするため）
--
-- 本番：デプロイ「前」にMySQLで1回だけ実行する
--   mysql -u root -p links_prog_exercise < V2__create_visitors.sql

CREATE TABLE IF NOT EXISTS visitors (
	visitor_no       INT          NOT NULL AUTO_INCREMENT COMMENT '訪問者番号（何人目か）',
	visitor_id       CHAR(36)     NOT NULL                COMMENT '訪問者ID（Cookieに保存したUUID）',
	first_visited_at DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '初回訪問日時',
	PRIMARY KEY (visitor_no),
	UNIQUE KEY uk_visitors_visitor_id (visitor_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='トップページの訪問者';
