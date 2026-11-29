/**
 * GetDueTasksLogic.java
 * メインメニューに出す、期限切れ・期限が近い未完了のタスクを取得するBOクラス（#71）
 */
package model;

import java.time.LocalDate;
import java.time.ZoneId;

import dao.TasksDAO;

public class GetDueTasksLogic {

	/**
	 * executeメソッド
	 * @param userId ユーザID
	 * @return 期限切れ・期限が近いタスクのまとめ
	 */
	public DueTaskSummary execute(String userId) {
		// 「今日」は、残りの日数（Task.calcDaysLeft）と同じく、サーバーのタイムゾーンで決める
		LocalDate until = LocalDate.now(ZoneId.systemDefault()).plusDays(DueTaskSummary.SOON_DAYS);
		return new DueTaskSummary(new TasksDAO().getDueTasks(userId, until));
	}
}
