/**
 * Task.java
 * タスク情報を格納するEntityモデルクラス(JavaBeans)
 */

/*
 * 日付の差分について
 * 参考サイト：
 * https://su-kun1899.hatenablog.com/entry/2017/04/28/230000
 * https://www.ne.jp/asahi/hishidama/home/tech/java/temporalAmount.html
 * https://qiita.com/tora_kouno/items/d230f904a2b768ccb319
 */
package model;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Date;

public class Task implements Serializable {
	
	private int taskId = 0;		// タスクID
	private String userId;		// タスクを登録したユーザのユーザID
	private String title;		// タスクタイトル
	private String contents;	// タスクの詳細
	private Date deadline;		// タスクの期限
	private String priority;	// タスクの優先度（高・中・低）
	private int daysLeft;		// 残りの日数
	private boolean completed;	// 完了していればtrue（#18）
	
	public Task() {}
	
	public Task(int taskId, String userId, String title, String contents, Date deadline, String priority) {
		this.taskId = taskId;
		this.userId = userId;
		this.title = title;
		this.contents = contents;
		this.deadline = deadline;
		this.priority = priority;
		this.daysLeft = this.calcDaysLeft();
	}
	
	/**
	 * コンストラクタ（DBから読み込んだタスク用。完了／未完了の状態を含む）
	 */
	public Task(int taskId, String userId, String title, String contents, Date deadline, String priority, boolean completed) {
		this(taskId, userId, title, contents, deadline, priority);
		this.completed = completed;
	}
	
	public Task(String userId, String title, String contents, Date deadline, String priority) {
		this.userId = userId;
		this.title = title;
		this.contents = contents;
		this.deadline = deadline;
		this.priority = priority;
		this.daysLeft = this.calcDaysLeft();
	}

	public int getTaskId() {
		return taskId;
	}

	public String getUserId() {
		return userId;
	}

	public String getTitle() {
		return title;
	}

	public String getContents() {
		return contents;
	}

	public Date getDeadline() {
		return deadline;
	}

	public String getPriority() {
		return priority;
	}
	
	public int getDaysLeft() {
		return daysLeft;
	}

	public boolean isCompleted() {
		return completed;
	}

	
	/**
	 * calcDaysLeftメソッド
	 * 今日の日付と期限との差分を取得する
	 * @return 今日の日付と期限の間の日数（期限が無い場合は0。期限が無いタスクは、入力チェックでエラーになる）
	 */
	private int calcDaysLeft() {
		if (this.deadline == null) {
			return 0;
		}
		LocalDate ldToday = LocalDate.now(ZoneId.systemDefault());
		LocalDate ldDeadline = LocalDate.ofInstant(this.deadline.toInstant(), ZoneId.systemDefault());
		return daysBetween(ldToday, ldDeadline);
	}

	/**
	 * daysBetweenメソッド
	 * 2つの日付の間の日数を求める（期限を過ぎていればマイナス）
	 *
	 * 以前は Period.between で「◯年◯か月◯日」に分けてから、年×365＋月×12＋日 で計算していた。
	 * 月×12 は「1か月を12日」として数えていたことになり、11月29日から12月31日（1か月と2日）が
	 * 14日になっていた。うるう年も考慮されていなかった。
	 * ChronoUnit.DAYS.between は、2つの日付の間の日数をそのまま数える。
	 * @param today 今日
	 * @param deadline 期限
	 * @return 日数
	 */
	static int daysBetween(LocalDate today, LocalDate deadline) {
		return (int) ChronoUnit.DAYS.between(today, deadline);
	}
	
}
