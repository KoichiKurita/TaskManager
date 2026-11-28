/**
 * VisitorsDAO.java
 * 訪問者情報（visitorsテーブル）の登録・取得を行うDAOクラス
 *
 * visitorsテーブル
 *   visitor_no       : 訪問者番号（何人目の訪問者か。AUTO_INCREMENTで自動採番）
 *   visitor_id       : 訪問者ID（ブラウザのCookieに保存したUUID）
 *   first_visited_at : 初回訪問日時
 */
package dao;

import static contents.AuthenticationInfo.*;	// DB認証情報

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class VisitorsDAO {

	// ログを出力する（出力先や形式は src/main/resources/logback.xml で設定する）
	private static final Logger log = LoggerFactory.getLogger(VisitorsDAO.class);

	/**
	 * findVisitorNoメソッド
	 * 訪問者IDから訪問者番号を取得する
	 * @param visitorId 訪問者ID（UUID文字列）
	 * @return 訪問者番号（未登録の場合はnull）
	 */
	public Integer findVisitorNo(String visitorId) {

		loadDriver();

		String sql = "SELECT visitor_no FROM visitors WHERE visitor_id = ?";

		// Connection・PreparedStatement・ResultSetをすべてtry-with-resourcesで自動クローズする
		try (Connection conn = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASS);
				PreparedStatement pStmt = conn.prepareStatement(sql)) {

			pStmt.setString(1, visitorId);

			try (ResultSet rs = pStmt.executeQuery()) {
				if (rs.next()) {
					return rs.getInt("visitor_no");
				}
			}

		} catch (SQLException e) {
			log.error("findVisitorNo：DBの処理中に例外が発生しました", e);
		}

		return null;
	}

	/**
	 * registerVisitorメソッド
	 * 新しい訪問者を登録し、採番された訪問者番号を返す
	 * @param visitorId 訪問者ID（UUID文字列）
	 * @return 採番された訪問者番号（失敗した場合はnull）
	 */
	public Integer registerVisitor(String visitorId) {

		loadDriver();

		String sql = "INSERT INTO visitors(visitor_id) VALUES(?)";

		// RETURN_GENERATED_KEYS を指定すると、AUTO_INCREMENTで採番された値を取得できる
		try (Connection conn = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASS);
				PreparedStatement pStmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

			pStmt.setString(1, visitorId);
			pStmt.executeUpdate();

			try (ResultSet keys = pStmt.getGeneratedKeys()) {
				if (keys.next()) {
					return keys.getInt(1);
				}
			}

		} catch (SQLException e) {
			log.error("registerVisitor：DBの処理中に例外が発生しました", e);
		}

		return null;
	}

	/**
	 * loadDriverメソッド
	 * JDBCドライバを読み込む
	 */
	private void loadDriver() {
		try {
			Class.forName("com.mysql.cj.jdbc.Driver");
		} catch (ClassNotFoundException e) {
			throw new IllegalStateException("JDBCドライバを読み込めませんでした", e);
		}
	}
}
