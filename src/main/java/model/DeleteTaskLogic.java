/**
 * DeleteTaskLogic.java
 * ログインユーザーが所有するタスクを削除するBOクラス
 */
package model;

import dao.TasksDAO;

public class DeleteTaskLogic {

	/**
	 * executeメソッド
	 * ログインユーザーが所有するタスクを削除する
	 * @param taskId 削除対象のタスクID
	 * @param loginUserId ログインユーザーのユーザID（セッションから取得した値）
	 * @return 処理結果（他のユーザーのタスクの場合はfalse）
	 */
	public boolean execute(int taskId, String loginUserId) {
		TasksDAO dao = new TasksDAO();
		boolean result = dao.deleteTask(taskId, loginUserId);
		return result;
	}
}
