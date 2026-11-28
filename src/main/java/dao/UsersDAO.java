/**
 * UsersDAO.java
 * ユーザー情報のデータベースへの登録・取得・編集・削除を行うDAOモデルクラス
 */
package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import model.PasswordHasher;
import model.User;

public class UsersDAO {

	// ログを出力する（出力先や形式は src/main/resources/logback.xml で設定する）
	private static final Logger log = LoggerFactory.getLogger(UsersDAO.class);
	
	/**
	 * checkUserメソッド
	 * ユーザIDを使用し、ユーザ情報をデータベースから検索する
	 * @param　ユーザID
	 * @return 登録されているかどうか（true or false）
	 */
	public boolean checkUser(String userId) {
		
		// プールから接続を借りる（try を抜けると、自動でプールに返す）
		try (Connection conn = ConnectionPool.getConnection()) {
			
			// SELECT文を準備
			String sql = "SELECT * FROM users WHERE user_id = ?";
			PreparedStatement pStmt = conn.prepareStatement(sql);
			
			// プレースホルダーに入れる値を挿入してSELECT文を完成させる(SQLインジェクション対策)
			pStmt.setString(1, userId);
			
			// SELECT文を実行し、結果票を取得
			ResultSet rs = pStmt.executeQuery();
			
			if (rs.next()) {
				// ユーザ情報の検索結果がある場合
				return true;
			} 
			
		} catch (SQLException e) { // データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("checkUser：DBの処理中に例外が発生しました", e);
		}
		
		return false;
	}
	
	
	/**
	 * findPassWordHashメソッド
	 * ユーザーIDに対応する、保存済みのパスワードのハッシュ値を取得する
	 * パスワードの照合は、SQLではなくJavaで行う（PasswordHasher・LoginLogic）。
	 * SQLの「=」で比べると、列の照合順序（大文字・小文字を区別しない設定）の影響を受けるため。
	 * @param userId ユーザID
	 * @return 保存されているハッシュ値（ユーザーが存在しない場合はnull）
	 */
	public String findPassWordHash(String userId) {
		
		String sql = "SELECT pass_word FROM users WHERE user_id = ?";
		
		try (Connection conn = ConnectionPool.getConnection();
				PreparedStatement pStmt = conn.prepareStatement(sql)) {
			
			pStmt.setString(1, userId);
			
			try (ResultSet rs = pStmt.executeQuery()) {
				if (rs.next()) {
					return rs.getString("pass_word");
				}
			}
			
		} catch (SQLException e) { // データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("findPassWordHash：DBの処理中に例外が発生しました", e);
		}
		
		return null;
	}
	
	
	/**
	 * createUserメソッド
	 * 1件分のユーザーをデータベースに登録する
	 * @param 1件分のユーザ情報
	 * @return 登録結果
	 */
	public boolean createUser(User user) {
		
		// プールから接続を借りる（try を抜けると、自動でプールに返す）
		try (Connection conn = ConnectionPool.getConnection()) {
			
			// ユーザー情報の検索結果がない場合、新規ユーザー登録を行う
			// INSERT文を準備
			String sql = "INSERT INTO users(user_id, pass_word) VALUES(?, ?)";
			PreparedStatement pStmt = conn.prepareStatement(sql);
			
			// プレースホルダーに入れる値を挿入してINSERT文を完成させる
			pStmt.setString(1, user.getUserId());
			pStmt.setString(2, PasswordHasher.hash(user.getPassWord()));	// 新方式（PBKDF2）でハッシュ化して保存
			
			// INSERT文を実行
			int result = pStmt.executeUpdate();
			
			if(result != 1) {	// 追加したデータが1件でない場合、登録処理終了
				log.warn("createUser：データベースへの登録件数が1件ではありませんでした（{}件）", result);
				
				return false;
			}
			
		} catch (SQLException e) {	// データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("createUser：DBの処理中に例外が発生しました", e);
		}
		
		return true;
	}
	
	
	/**
	 * editUserメソッド
	 * 既に登録されているユーザのユーザID, パスワードを修正する
	 * @param beforeEditUserId 変更対象のユーザのユーザID
	 * @param AfterEditUser　変更後のユーザ情報（ユーザID, パスワード）
	 * @return 修正結果
	 */
	public boolean editUser(String beforeEditUserId, User AfterEditUser) {
		
		// プールから接続を借りる（try を抜けると、自動でプールに返す）
		try (Connection conn = ConnectionPool.getConnection()) {
			
			// UPDATE文を準備
			String sql = "UPDATE users SET user_id = ?, pass_word = ? WHERE user_id = ?";
			PreparedStatement pStmt = conn.prepareStatement(sql);
			
			// プレースホルダーに入れる値を挿入してUPDATE文を完成させる
			pStmt.setString(1, AfterEditUser.getUserId());
			pStmt.setString(2, PasswordHasher.hash(AfterEditUser.getPassWord()));	// 新方式（PBKDF2）でハッシュ化して保存
			pStmt.setString(3, beforeEditUserId);
			
			// UPDATE文を実行
			int result = pStmt.executeUpdate();
			
			if(result != 1) {	// 追加したデータが1件でない場合、登録処理終了
				log.warn("editUser：データベースへの変更件数が1件ではありませんでした（{}件）", result);
				return false;
			}
			
		} catch (SQLException e) {	// データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("editUser：DBの処理中に例外が発生しました", e);
		}
		
		return true;
	}
	
	
	/**
	 * editPassWordメソッド
	 * 既に登録されているユーザのパスワードを修正する
	 * @param user 変更後のパスワードが含まれたユーザ情報
	 * @return 修正結果
	 */
	public boolean editPassWord(User user) {
		
		// プールから接続を借りる（try を抜けると、自動でプールに返す）
		try (Connection conn = ConnectionPool.getConnection()) {
			
			// UPDATE文を準備
			String sql = "UPDATE users SET pass_word = ? WHERE user_id = ?";
			PreparedStatement pStmt = conn.prepareStatement(sql);
			
			// プレースホルダーに入れる値を挿入してUPDATE文を完成させる
			pStmt.setString(1, PasswordHasher.hash(user.getPassWord()));	// 新方式（PBKDF2）でハッシュ化して保存
			pStmt.setString(2, user.getUserId());
			
			// UPDATE文を実行
			int result = pStmt.executeUpdate();
			
			if(result != 1) {	// 変更したデータが1件でない場合、登録処理終了
				log.warn("editPassWord：データベースへの変更件数が1件ではありませんでした（{}件）", result);
				return false;
			}
			
		} catch (SQLException e) {	// データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("editPassWord：DBの処理中に例外が発生しました", e);
		}
		
		return true;
	}
	
	
	/**
	 * deleteUserメソッド
	 * データベースから1件分のユーザ情報を削除する
	 * @param userId 削除対象のユーザのユーザID
	 * @return 削除結果
	 */
	public boolean deleteUser(String userId) {
		
		// プールから接続を借りる（try を抜けると、自動でプールに返す）
		try (Connection conn = ConnectionPool.getConnection()) {
			
			// DELETE文を準備
			String sql = "DELETE FROM users WHERE user_id = ?";
			PreparedStatement pStmt = conn.prepareStatement(sql);
			
			// プレースホルダーに入れる値を挿入してDELETE文を完成させる
			pStmt.setString(1, userId);
			
			// DELETE文を実行
			int result = pStmt.executeUpdate();
			
			if(result != 1) {	// 削除したデータが1件でない場合、登録処理終了
				log.warn("deleteUser：データベースへの削除件数が1件ではありませんでした（{}件）", result);
				return false;
			}
			
		} catch (SQLException e) {	// データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("deleteUser：DBの処理中に例外が発生しました", e);
		}
		
		return true;
	}

	/**
	 * deleteUserWithTasksメソッド
	 * ユーザーと、そのユーザーのタスクを、1つのトランザクションで削除する
	 *
	 * users と tasks には外部キーが無いため、ユーザーだけを削除すると、タスクが持ち主のいないデータとして残る。
	 * また、2つの DELETE を別々に実行すると、途中で失敗したときに、片方だけが削除された状態になる。
	 * トランザクションにすると、両方とも削除されるか、どちらも削除されないかの、どちらかになる。
	 * @param userId 削除するユーザーのユーザID
	 * @return ユーザーを1件削除できたらtrue（ユーザーが見つからなければfalse。その場合は何も削除しない）
	 */
	public boolean deleteUserWithTasks(String userId) {

		try (Connection conn = ConnectionPool.getConnection()) {
			// 自動コミットを止めて、トランザクションを始める
			conn.setAutoCommit(false);
			try (PreparedStatement deleteTasks = conn.prepareStatement("DELETE FROM tasks WHERE user_id = ?");
					PreparedStatement deleteUser = conn.prepareStatement("DELETE FROM users WHERE user_id = ?")) {

				// 先にタスクを削除する（タスクが0件でもよい）
				deleteTasks.setString(1, userId);
				int tasks = deleteTasks.executeUpdate();

				// ユーザーを削除する
				deleteUser.setString(1, userId);
				int users = deleteUser.executeUpdate();

				if (users != 1) {
					// ユーザーが見つからない：タスクの削除も取り消す
					conn.rollback();
					log.warn("deleteUserWithTasks：ユーザーの削除件数が1件ではありませんでした（{}件） user={}", users, userId);
					return false;
				}

				// 両方とも成功したので、確定する
				conn.commit();
				log.info("ユーザーを削除しました：user={} 削除したタスク={}件", userId, tasks);
				return true;

			} catch (SQLException e) {
				// 途中で失敗した：それまでの削除をすべて取り消す
				conn.rollback();
				throw e;
			} finally {
				// プールに返す前に、自動コミットを元に戻す（次にこの接続を借りる処理に影響しないように）
				conn.setAutoCommit(true);
			}

		} catch (SQLException e) {	// データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("deleteUserWithTasks：DBの処理中に例外が発生しました", e);
		}
	}

	/**
	 * ユーザIDの変更の結果
	 */
	public enum ChangeUserIdResult {
		CHANGED,		// 変更した
		DUPLICATE,		// 新しいユーザIDは、すでにほかのユーザーが使っている
		NOT_FOUND		// 今のユーザIDのユーザーが見つからない
	}

	/**
	 * changeUserIdメソッド
	 * ユーザーのユーザIDと、そのユーザーのタスクのユーザIDを、1つのトランザクションで書き換える
	 *
	 * 新しいユーザIDが使われていないかは、呼び出す前に確認しているが、確認してから書き換えるまでの間に、
	 * ほかの人が同じユーザIDで登録する可能性がある。その場合は、users の主キーの重複で例外になるので、
	 * DUPLICATE として返す（主キーが、最後の守りになる）。
	 * @param currentUserId 今のユーザID
	 * @param newUserId 新しいユーザID
	 * @return 結果
	 */
	public ChangeUserIdResult changeUserId(String currentUserId, String newUserId) {

		try (Connection conn = ConnectionPool.getConnection()) {
			// 自動コミットを止めて、トランザクションを始める
			conn.setAutoCommit(false);
			try (PreparedStatement updateUser = conn.prepareStatement("UPDATE users SET user_id = ? WHERE user_id = ?");
					PreparedStatement updateTasks = conn.prepareStatement("UPDATE tasks SET user_id = ? WHERE user_id = ?")) {

				// 先にユーザーを書き換える（新しいユーザIDが重複していれば、ここで例外になる）
				updateUser.setString(1, newUserId);
				updateUser.setString(2, currentUserId);
				int users = updateUser.executeUpdate();

				if (users != 1) {
					conn.rollback();
					log.warn("changeUserId：ユーザーの変更件数が1件ではありませんでした（{}件） user={}", users, currentUserId);
					return ChangeUserIdResult.NOT_FOUND;
				}

				// タスクのユーザIDも書き換える（タスクが0件でもよい）
				updateTasks.setString(1, newUserId);
				updateTasks.setString(2, currentUserId);
				int tasks = updateTasks.executeUpdate();

				// 両方とも成功したので、確定する
				conn.commit();
				log.info("ユーザーIDを変更しました：{} → {} 書き換えたタスク={}件", currentUserId, newUserId, tasks);
				return ChangeUserIdResult.CHANGED;

			} catch (SQLIntegrityConstraintViolationException e) {
				// 新しいユーザIDが、すでに使われていた（主キーの重複）
				conn.rollback();
				log.warn("changeUserId：新しいユーザーIDはすでに使われています：{} → {}", currentUserId, newUserId);
				return ChangeUserIdResult.DUPLICATE;
			} catch (SQLException e) {
				// 途中で失敗した：それまでの書き換えをすべて取り消す
				conn.rollback();
				throw e;
			} finally {
				// プールに返す前に、自動コミットを元に戻す
				conn.setAutoCommit(true);
			}

		} catch (SQLException e) {	// データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("changeUserId：DBの処理中に例外が発生しました", e);
		}
	}
}
