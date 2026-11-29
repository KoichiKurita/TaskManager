/**
 * TasksDAO.java
 * ユーザー情報のデータベースへの登録・取得を行うDAOモデルクラス
 */

// java.util.Dateからjava.sql.Dateへの変換について
// 参考サイト：https://www.delftstack.com/ja/howto/java/java-util-date-to-java-sql-date/

package dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import model.Pagination;
import model.Task;
import model.TaskQuery;

public class TasksDAO {

	// ログを出力する（出力先や形式は src/main/resources/logback.xml で設定する）
	private static final Logger log = LoggerFactory.getLogger(TasksDAO.class);
	
	/**
	 * getTasksメソッド（1ページ分だけ取得する。#20）
	 * @param userId ユーザID
	 * @param query 並び替え・絞り込みの条件
	 * @param pagination ページ分けの計算結果（LIMIT・OFFSET に使う）
	 * @return 条件に合うタスクのうち、表示するページの分
	 */
	public List<Task> getTasks(String userId, TaskQuery query, Pagination pagination) {
		return findTasks(userId, query, pagination);
	}
	
	/**
	 * countTasksメソッド
	 * 条件に合うタスクの件数を数える（ページ数の計算に使う。#20）
	 * @param userId ユーザID
	 * @param query 並び替え・絞り込みの条件（絞り込みだけを使う）
	 * @return 条件に合うタスクの件数
	 */
	public int countTasks(String userId, TaskQuery query) {
		
		StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM tasks");
		appendWhere(sql, query);
		
		try (Connection conn = ConnectionPool.getConnection();
				PreparedStatement pStmt = conn.prepareStatement(sql.toString())) {
			
			bindWhere(pStmt, userId, query);
			try (ResultSet rs = pStmt.executeQuery()) {
				rs.next();
				return rs.getInt(1);
			}
			
		} catch (SQLException e) { // データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("countTasks：DBの処理中に例外が発生しました", e);
		}
	}
	
	/**
	 * findTasksメソッド
	 * 条件に合うタスクを取得する（pagination が null ならすべて、あれば1ページ分）
	 */
	private List<Task> findTasks(String userId, TaskQuery query, Pagination pagination) {
		
		List<Task> taskList = new ArrayList<>();
		
		// SELECT文を組み立てる
		// 絞り込みの値は ? で渡す。ORDER BY は TaskQuery が決めておいた文字列だけを使う（画面から受け取った文字列は入れない）
		StringBuilder sql = new StringBuilder("SELECT * FROM tasks");
		appendWhere(sql, query);
		sql.append(" ORDER BY ").append(query.orderBy());
		if (pagination != null) {
			// LIMIT・OFFSET も ? で渡す
			sql.append(" LIMIT ? OFFSET ?");
		}
		
		// プールから接続を借りる（try を抜けると、自動でプールに返す）
		try (Connection conn = ConnectionPool.getConnection();
				PreparedStatement pStmt = conn.prepareStatement(sql.toString())) {
			
			// プレースホルダーに入れる値を挿入してSELECT文を完成させる(SQLインジェクション対策)
			int i = bindWhere(pStmt, userId, query);
			if (pagination != null) {
				pStmt.setInt(i++, pagination.getLimit());
				pStmt.setInt(i++, pagination.getOffset());
			}
			
			// SELECT文を実行し、結果票を取得
			try (ResultSet rs = pStmt.executeQuery()) {
				while (rs.next()) {
					// ユーザ情報の検索結果がある場合、Taskインスタンスを生成し、ArrayListに格納する
					taskList.add(toTask(rs));
				}
			}
			
		} catch (SQLException e) { // データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("findTasks：DBの処理中に例外が発生しました", e);
		}
		
		return taskList;
	}
	
	/**
	 * getDueTasksメソッド（#71）
	 * 期限が until 以前（期限切れを含む）の、未完了のタスクを取得する（メインメニューの「期限が近いタスク」に使う）
	 * @param userId ユーザID
	 * @param until この日までに期限が来るタスクを取得する
	 * @return 期限が近い順のタスク一覧
	 */
	public List<Task> getDueTasks(String userId, LocalDate until) {
		
		List<Task> taskList = new ArrayList<>();
		String sql = "SELECT * FROM tasks WHERE user_id = ? AND completed = 0 AND deadline <= ? ORDER BY deadline ASC, task_id ASC";
		
		try (Connection conn = ConnectionPool.getConnection();
				PreparedStatement pStmt = conn.prepareStatement(sql)) {
			
			pStmt.setString(1, userId);
			pStmt.setDate(2, java.sql.Date.valueOf(until));
			try (ResultSet rs = pStmt.executeQuery()) {
				while (rs.next()) {
					taskList.add(toTask(rs));
				}
			}
			
		} catch (SQLException e) { // データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("getDueTasks：DBの処理中に例外が発生しました", e);
		}
		
		return taskList;
	}
	
	/**
	 * toTaskメソッド
	 * 検索結果の1行から、Taskを作る（一覧の取得と、期限が近いタスクの取得で共通）
	 */
	private static Task toTask(ResultSet rs) throws SQLException {
		return new Task(rs.getInt("task_id"), 
				rs.getString("user_id"), 
				rs.getString("title"), 
				rs.getString("contents"), 
				new java.util.Date(rs.getDate("deadline").getTime()), 
				rs.getString("priority"),
				rs.getBoolean("completed"));
	}
	
	/**
	 * appendWhereメソッド
	 * 一覧の取得と件数の数え方で、同じ WHERE を使う（件数とページの中身がずれないように）
	 */
	private static void appendWhere(StringBuilder sql, TaskQuery query) {
		sql.append(" WHERE user_id = ?");
		if (query.completedFilter() != null) {
			sql.append(" AND completed = ?");
		}
		if (query.priorityFilter() != null) {
			sql.append(" AND priority = ?");
		}
		if (query.keywordPattern() != null) {
			// タスク名・タスク内容のどちらかに含むもの（! を「次の文字をただの文字として扱う」印にする。#70）
			sql.append(" AND (title LIKE ? ESCAPE '!' OR contents LIKE ? ESCAPE '!')");
		}
	}
	
	/**
	 * bindWhereメソッド
	 * appendWhere で作った ? に、値を入れる
	 * @return 次に値を入れる ? の番号
	 */
	private static int bindWhere(PreparedStatement pStmt, String userId, TaskQuery query) throws SQLException {
		int i = 1;
		pStmt.setString(i++, userId);
		if (query.completedFilter() != null) {
			pStmt.setBoolean(i++, query.completedFilter());
		}
		if (query.priorityFilter() != null) {
			pStmt.setString(i++, query.priorityFilter());
		}
		if (query.keywordPattern() != null) {
			pStmt.setString(i++, query.keywordPattern());
			pStmt.setString(i++, query.keywordPattern());
		}
		return i;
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
		
		// プールから接続を借りる（try を抜けると、自動でプールに返す）
		try (Connection conn = ConnectionPool.getConnection()) {
			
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
						rs.getString("priority"),
						rs.getBoolean("completed"));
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
		
		// プールから接続を借りる（try を抜けると、自動でプールに返す）
		try (Connection conn = ConnectionPool.getConnection()) {
			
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
		
		// プールから接続を借りる（try を抜けると、自動でプールに返す）
		try (Connection conn = ConnectionPool.getConnection()) {
			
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
		
		// プールから接続を借りる（try を抜けると、自動でプールに返す）
		try (Connection conn = ConnectionPool.getConnection()) {
			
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
		
		// プールから接続を借りる（try を抜けると、自動でプールに返す）
		try (Connection conn = ConnectionPool.getConnection()) {
			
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

	/**
	 * setCompletedメソッド
	 * ログインユーザーが所有するタスクの、完了／未完了を切り替える（#18）
	 * 他のユーザーのタスクIDを指定された場合は、変更しない（falseを返す）
	 * @param taskId タスクID
	 * @param loginUserId ログインユーザーのユーザID（必ずセッションから取得した値を渡すこと）
	 * @param completed 完了にするならtrue、未完了に戻すならfalse
	 * @return 変更できたらtrue（タスクが無い、または他のユーザーのタスクならfalse）
	 */
	public boolean setCompleted(int taskId, String loginUserId, boolean completed) {

		// 他のユーザーのタスクを変更できないよう、user_id も条件に入れる（Phase1 PR④と同じ）
		String sql = "UPDATE tasks SET completed = ? WHERE task_id = ? AND user_id = ?";

		try (Connection conn = ConnectionPool.getConnection();
				PreparedStatement pStmt = conn.prepareStatement(sql)) {

			pStmt.setBoolean(1, completed);
			pStmt.setInt(2, taskId);
			pStmt.setString(3, loginUserId);

			int result = pStmt.executeUpdate();
			if (result != 1) {
				log.warn("setCompleted：データベースへの変更件数が1件ではありませんでした（{}件） taskId={} user={}", result, taskId, loginUserId);
				return false;
			}

		} catch (SQLException e) {	// データベース処理中に例外が発生した場合：呼び出し元に知らせる（エラーページで表示・記録する）
			throw new DataAccessException("setCompleted：DBの処理中に例外が発生しました", e);
		}

		return true;
	}
}
