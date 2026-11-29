/**
 * DueTaskSummary.java
 * メインメニューに出す「期限切れ」と「期限が近い」未完了のタスクのまとめ（#71）
 *
 * 渡されたタスクを、残りの日数（Task.getDaysLeft()）で2つに分ける
 *   ・期限切れ  ：残りの日数が0より小さい（期限の日を過ぎた）
 *   ・期限が近い：残りの日数が 0〜SOON_DAYS（今日が期限のタスクを含む）
 * 完了したタスクと、期限がまだ先のタスクは、どちらにも入れない。
 * 画面が長くならないように、それぞれ期限が近い順に MAX_SHOWN 件までを表示用に持ち、件数は全体で数える。
 *
 * DBやServletを使わないので、JUnitでテストできる
 */
package model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class DueTaskSummary {

	/** 「期限が近い」とする日数（今日から何日後までか） */
	public static final int SOON_DAYS = 3;

	/** 表示する件数の上限（それぞれの一覧ごと） */
	public static final int MAX_SHOWN = 5;

	private final List<Task> overdue;
	private final List<Task> dueSoon;
	private final int overdueCount;
	private final int dueSoonCount;

	/**
	 * コンストラクタ
	 * @param tasks 対象のタスク（ほかのタスクが混ざっていても、ここで振り分ける）
	 */
	public DueTaskSummary(List<Task> tasks) {
		List<Task> allOverdue = new ArrayList<>();
		List<Task> allDueSoon = new ArrayList<>();
		for (Task task : tasks) {
			if (task.isCompleted() || task.getDeadline() == null) {
				continue;
			}
			int days = task.getDaysLeft();
			if (days < 0) {
				allOverdue.add(task);
			} else if (days <= SOON_DAYS) {
				allDueSoon.add(task);
			}
		}
		// 期限が近い順（同じ期限なら登録した順）に並べる
		Comparator<Task> byDeadline = Comparator.comparing(Task::getDeadline).thenComparingInt(Task::getTaskId);
		allOverdue.sort(byDeadline);
		allDueSoon.sort(byDeadline);

		this.overdueCount = allOverdue.size();
		this.dueSoonCount = allDueSoon.size();
		this.overdue = Collections.unmodifiableList(new ArrayList<>(allOverdue.subList(0, Math.min(MAX_SHOWN, overdueCount))));
		this.dueSoon = Collections.unmodifiableList(new ArrayList<>(allDueSoon.subList(0, Math.min(MAX_SHOWN, dueSoonCount))));
	}

	/** 期限切れのタスク（期限が古い順に MAX_SHOWN 件まで） */
	public List<Task> getOverdue() {
		return overdue;
	}

	/** 期限切れのタスクの件数（全体） */
	public int getOverdueCount() {
		return overdueCount;
	}

	/** 表示しきれなかった期限切れのタスクの件数 */
	public int getOverdueHidden() {
		return overdueCount - overdue.size();
	}

	/** 期限が近いタスク（期限が近い順に MAX_SHOWN 件まで） */
	public List<Task> getDueSoon() {
		return dueSoon;
	}

	/** 期限が近いタスクの件数（全体） */
	public int getDueSoonCount() {
		return dueSoonCount;
	}

	/** 表示しきれなかった期限が近いタスクの件数 */
	public int getDueSoonHidden() {
		return dueSoonCount - dueSoon.size();
	}

	/** 「期限が近い」とする日数（画面の文言に使う） */
	public int getSoonDays() {
		return SOON_DAYS;
	}

	/**
	 * 期限切れも、期限が近いタスクも無いか（JSPでは ${dueSummary.nothingDue}）
	 * isEmpty という名前にすると、JSPで ${dueSummary.empty} と書くことになるが、
	 * empty はEL式の予約語なので、JSPのコンパイルでエラーになる
	 */
	public boolean isNothingDue() {
		return overdueCount == 0 && dueSoonCount == 0;
	}
}
