/**
 * TasksDAO.java
 * ユーザー情報のデータベースへの登録・取得を行うDAOモデルクラス
 */

// java.util.Dateからjava.sql.Dateへの変換について
// 参考サイト：https://www.delftstack.com/ja/howto/java/java-util-date-to-java-sql-date/

package dao;

import static contents.AuthenticationInfo.*;	// DB認証情報

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import model.Task;

public class TasksDAO {

	// ログを出力する（出力先や形式は src/main/resources/logback.xml で設定する）
	private static final Logger log = LoggerFactory.getLogger(TasksDAO.class);
	
	/**
	 * getAllTasksメソッド
	 * ユーザ情報を使用しタスク一覧をデータベースから取得する
	 * @param ユーザ情報
	 * @return データベースから取得したタスク一覧
	 */
	public List<Task> getAllTasks(String userId) {
		
		List<Task> taskList = new ArrayList<>();
		
		// JDBCドライバ読み込み
		try {
			Class.forName("com.mysql.cj.jdbc.Driver");
		} catch (ClassNotFoundException e) {
			throw new IllegalStateException("JDBCドライバを読み込めませんでした");
		}
		
		// データベースに接続（データベースの切断はプログラム終了時に自動で実行される）
		try (Connection conn = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASS)) {
			
			// SELECT文を準備
			String sql = "SELECT * FROM tasks WHERE user_id = ?";
			PreparedStatement pStmt = conn.prepareStatement(sql);
			
			// プレースホルダーに入れる値を挿入してSELECT文を完成させる(SQLインジェクション対策)
			pStmt.setString(1, userId);
			
			// SELECT文を実行し、結果票を取得
			ResultSet rs = pStmt.executeQuery();
			
			while (rs.next()) {
				// ユーザ情報の検索結果がある場合、Taskインスタンスを生成し、ArrayListに格納する
				Task task = new Task(rs.getInt("task_id"), 
						rs.getString("user_id"), 
						rs.getString("title"), 
						rs.getString("contents"), 
						new java.util.Date(rs.getDate("deadline").getTime()), 
						rs.getString("priority"));
				taskList.add(task);
			}
			
		} catch (SQLException e) { // データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("getAllTasks：DBの処理中に例外が発生しました", e);
		}
		
		return taskList;
	}
	
	
	/**
	 * getTaskメソッド
	 * ログインユーザーが所有する1件のタスク情報を取得する
	 * 他のユーザーのタスクIDを指定された場合は、取得できない（nullを返す）
	 * @param taskId タスクID
	 * @param loginUserId ログインユーザーのユーザID（必ずセッションから取得した値を渡すこと）
	 * @return 1件のタスク情報（存在しない、または他のユーザーのタスクの場合はnull）
	 */
	public Task getTask(int taskId, String loginUserId) {
		
		Task task = null;
		
		// JDBCドライバ読み込み
		try {
			Class.forName("com.mysql.cj.jdbc.Driver");
		} catch (ClassNotFoundException e) {
			throw new IllegalStateException("JDBCドライバを読み込めませんでした");
		}
		
		// データベースに接続（データベースの切断はプログラム終了時に自動で実行される）
		try (Connection conn = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASS)) {
			
			// SELECT文を準備
			// 所有者（user_id）も条件に含め、他のユーザーのタスクを取得できないようにする（認可チェック）
			String sql = "SELECT * FROM tasks WHERE task_id = ? AND user_id = ?";
			PreparedStatement pStmt = conn.prepareStatement(sql);
			
			// プレースホルダーに入れる値を挿入してSELECT文を完成させる(SQLインジェクション対策)
			pStmt.setInt(1, taskId);
			pStmt.setString(2, loginUserId);
			
			// SELECT文を実行し、結果票を取得
			ResultSet rs = pStmt.executeQuery();
			
			if (rs.next()) {
				// ユーザ情報の検索結果がある場合、Taskインスタンスを生成し、ArrayListに格納する
				task = new Task(rs.getInt("task_id"), 
						rs.getString("user_id"), 
						rs.getString("title"), 
						rs.getString("contents"), 
						new java.util.Date(rs.getDate("deadline").getTime()), 
						rs.getString("priority"));
			}
			
		} catch (SQLException e) { // データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("getTask：DBの処理中に例外が発生しました", e);
		}
		
		return task;
	}
	
	
	/**
	 * addTaskメソッド
	 * 1件分のタスクをデータベースに登録する
	 * @param 1件分のタスク情報
	 * @return 登録結果
	 */
	public boolean addTask(Task task) {
		
		// JDBCドライバ読み込み
		try {
			Class.forName("com.mysql.cj.jdbc.Driver");
		} catch (ClassNotFoundException e) {
			throw new IllegalStateException("JDBCドライバを読み込めませんでした");
		}
		
		// データベースに接続（データベースの切断はプログラム終了時に自動で実行される）
		try (Connection conn = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASS)) {
			
			// INSERT文を準備
			String sql = "INSERT INTO tasks(user_id, title, contents, deadline, priority) VALUES(?, ?, ?, ?, ?)";
			PreparedStatement pStmt = conn.prepareStatement(sql);
			
			// プレースホルダーに入れる値を挿入してINSERT文を完成させる
			pStmt.setString(1, task.getUserId());
			pStmt.setString(2, task.getTitle());
			pStmt.setString(3, task.getContents());
			pStmt.setDate(4, new java.sql.Date(task.getDeadline().getTime()));
			pStmt.setString(5, task.getPriority());
			
			// INSERT文を実行
			int result = pStmt.executeUpdate();
			
			if(result != 1) {	// 追加したデータが1件でない場合、登録処理終了
				log.warn("addTask：データベースへの登録件数が1件ではありませんでした（{}件）", result);
				return false;
			}
			
		} catch (SQLException e) {	// データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("addTask：DBの処理中に例外が発生しました", e);
		}
		
		return true;
	}
	
	
	/**
	 * editTaskメソッド
	 * ログインユーザーが所有するタスクのタイトル、詳細、期限、優先度を修正する
	 * 他のユーザーのタスクIDを指定された場合は、更新されない（falseを返す）
	 * @param task 修正後のタスク情報
	 * @param loginUserId ログインユーザーのユーザID（必ずセッションから取得した値を渡すこと）
	 * @return 修正結果
	 */
	public boolean editTask(Task task, String loginUserId) {
		
		// JDBCドライバ読み込み
		try {
			Class.forName("com.mysql.cj.jdbc.Driver");
		} catch (ClassNotFoundException e) {
			throw new IllegalStateException("JDBCドライバを読み込めませんでした");
		}
		
		// データベースに接続（データベースの切断はプログラム終了時に自動で実行される）
		try (Connection conn = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASS)) {
			
			// UPDATE文を準備
			// 所有者（user_id）も条件に含め、他のユーザーのタスクを更新できないようにする（認可チェック）
			String sql = "UPDATE tasks SET title = ?, contents = ?, deadline = ?, priority = ? WHERE task_id = ? AND user_id = ?";
			PreparedStatement pStmt = conn.prepareStatement(sql);
			
			// プレースホルダーに入れる値を挿入してUPDATE文を完成させる
			pStmt.setString(1, task.getTitle());
			pStmt.setString(2, task.getContents());
			pStmt.setDate(3, new java.sql.Date(task.getDeadline().getTime()));
			pStmt.setString(4, task.getPriority());
			pStmt.setInt(5, task.getTaskId());
			pStmt.setString(6, loginUserId);
			
			// UPDATE文を実行
			int result = pStmt.executeUpdate();
			
			if(result != 1) {	// 変更したデータが1件でない場合（存在しない、または他のユーザーのタスク）、処理終了
				log.warn("editTask：データベースへの変更件数が1件ではありませんでした（{}件） taskId={} user={}", result, task.getTaskId(), loginUserId);
				return false;
			}
			
		} catch (SQLException e) {	// データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("editTask：DBの処理中に例外が発生しました", e);
		}
		
		return true;
	}
	
	
	/**
	 * deleteTaskメソッド
	 * ログインユーザーが所有する1件分のタスクをデータベースから削除する
	 * 他のユーザーのタスクIDを指定された場合は、削除されない（falseを返す）
	 * @param taskId 削除対象のタスクのタスクID
	 * @param loginUserId ログインユーザーのユーザID（必ずセッションから取得した値を渡すこと）
	 * @return 削除結果
	 */
	public boolean deleteTask(int taskId, String loginUserId) {
		
		// JDBCドライバ読み込み
		try {
			Class.forName("com.mysql.cj.jdbc.Driver");
		} catch (ClassNotFoundException e) {
			throw new IllegalStateException("JDBCドライバを読み込めませんでした");
		}
		
		// データベースに接続（データベースの切断はプログラム終了時に自動で実行される）
		try (Connection conn = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASS)) {
			
			// DELETE文を準備
			// 所有者（user_id）も条件に含め、他のユーザーのタスクを削除できないようにする（認可チェック）
			String sql = "DELETE FROM tasks WHERE task_id = ? AND user_id = ?";
			PreparedStatement pStmt = conn.prepareStatement(sql);
			
			// プレースホルダーに入れる値を挿入してDELETE文を完成させる
			pStmt.setInt(1, taskId);
			pStmt.setString(2, loginUserId);
			
			// DELETE文を実行
			int result = pStmt.executeUpdate();
			
			if(result != 1) {	// 削除したデータが1件でない場合（存在しない、または他のユーザーのタスク）、処理終了
				log.warn("deleteTask：データベースへの削除件数が1件ではありませんでした（{}件） taskId={} user={}", result, taskId, loginUserId);
				return false;
			}
			
		} catch (SQLException e) {	// データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("deleteTask：DBの処理中に例外が発生しました", e);
		}
		
		return true;
	}
	
	
	/**
	 * deleteTasksForUserメソッド
	 * ユーザが保有する全タスクを削除する
	 * @param userId ユーザID
	 * @return　削除結果
	 */
	public boolean deleteAllTasksForUser(String userId) {
		
		// JDBCドライバ読み込み
		try {
			Class.forName("com.mysql.cj.jdbc.Driver");
		} catch (ClassNotFoundException e) {
			throw new IllegalStateException("JDBCドライバを読み込めませんでした");
		}
		
		// データベースに接続（データベースの切断はプログラム終了時に自動で実行される）
		try (Connection conn = DriverManager.getConnection(JDBC_URL, DB_USER, DB_PASS)) {
			
			// DELETE文を準備
			String sql = "DELETE FROM tasks WHERE user_id = ?";
			PreparedStatement pStmt = conn.prepareStatement(sql);
			
			// プレースホルダーに入れる値を挿入してDELETE文を完成させる
			pStmt.setString(1, userId);
			
			// DELETE文を実行
			int result = pStmt.executeUpdate();
			
			if(result < 1) {	// 削除したデータが1件未満の場合、登録処理終了
				log.warn("deleteAllTasksForUser：データベースへの削除件数が1件未満でした（{}件）", result);
				return false;
			}
			
		} catch (SQLException e) {	// データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("deleteAllTasksForUser：DBの処理中に例外が発生しました", e);
		}
		
		return true;
	}
}
