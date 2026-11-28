/**
 * HealthCheckDAO.java
 * データベースに接続できるかを確認するDAOクラス（ヘルスチェック用）
 */
package dao;

import static contents.AuthenticationInfo.*;	// DB認証情報

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class HealthCheckDAO {

	// ログを出力する（出力先や形式は src/main/resources/logback.xml で設定する）
	private static final Logger log = LoggerFactory.getLogger(HealthCheckDAO.class);

	// DBの応答を待つ最大秒数
	private static final int TIMEOUT_SECONDS = 3;

	/**
	 * isDatabaseUpメソッド
	 * DBに接続し、応答があるかを確認する
	 * @return 接続できればtrue、できなければfalse
	 */
	public boolean isDatabaseUp() {
		try {
			Class.forName("com.mysql.cj.jdbc.Driver");
			DriverManager.setLoginTimeout(TIMEOUT_SECONDS);

			try (Connection conn = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASS)) {
				// isValid：DBに軽い問い合わせを送り、指定秒数以内に応答があればtrue
				return conn.isValid(TIMEOUT_SECONDS);
			}

		} catch (ClassNotFoundException | SQLException e) {
			log.warn("ヘルスチェック：DBに接続できません（{}）", e.getMessage());
			return false;

		} catch (LinkageError e) {
			// 設定ファイル（taskmanager.properties）が読めない場合、
			// AuthenticationInfoのクラス初期化に失敗してここに来る
			log.error("ヘルスチェック：認証情報の設定を読み込めません", e);
			return false;
		}
	}
}
