/**
 * EditTaskLogic.java
 * ログインユーザーが所有するタスクを編集するBOクラス
 */
package model;

import dao.TasksDAO;

public class EditTaskLogic {

	/**
	 * executeメソッド
	 * ログインユーザーが所有するタスクを編集する
	 * @param task 編集後のタスク情報
	 * @param loginUserId ログインユーザーのユーザID（セッションから取得した値）
	 * @return 処理結果（他のユーザーのタスクの場合はfalse）
	 */
	public boolean execute(Task task, String loginUserId) {
		TasksDAO dao = new TasksDAO();
		boolean result = dao.editTask(task, loginUserId);
		return result;
	}
}
