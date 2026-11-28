/**
 * GetTaskLogic.java
 * ログインユーザーが所有する1件のタスクを取得するBOクラス
 */
package model;

import dao.TasksDAO;

public class GetTaskLogic {
	
	/**
	 * executeメソッド
	 * ログインユーザーが所有する1件のタスクを取得する
	 * @param taskId タスクID
	 * @param loginUserId ログインユーザーのユーザID（セッションから取得した値）
	 * @return 1件分のタスク（存在しない、または他のユーザーのタスクの場合はnull）
	 */
	public Task execute(int taskId, String loginUserId) {
		TasksDAO dao = new TasksDAO();
		Task task = dao.getTask(taskId, loginUserId);
		return task;
	}
}
