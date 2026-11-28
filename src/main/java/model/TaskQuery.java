/**
 * TaskQuery.java
 * タスク一覧の並び替え・絞り込みの条件（#19）
 *
 * 画面から受け取った値（sort・status・priority）は、決めておいた選択肢（許可リスト）にあるものだけを使い、
 * それ以外の値（おかしな値・SQLの断片など）は、既定の値にする。
 *
 * SQLインジェクションへの対策
 *   ・絞り込みの値（完了／未完了・優先度）は、PreparedStatement の ? で渡す
 *   ・並び替え（ORDER BY）には ? が使えない（列名や ASC・DESC は「値」ではないため）。
 *     そこで、受け取った文字列はSQLに入れず、選択肢ごとに決めておいた ORDER BY の文字列から選ぶ
 */
package model;

import java.util.LinkedHashMap;
import java.util.Map;

public final class TaskQuery {

	// 並び順の選択肢：画面に送る値 → { 画面に出す名前, ORDER BY の内容 }
	private static final Map<String, String[]> SORTS = new LinkedHashMap<>();
	static {
		SORTS.put("deadline_asc", new String[] { "期限が近い順", "deadline ASC, task_id ASC" });
		SORTS.put("deadline_desc", new String[] { "期限が遠い順", "deadline DESC, task_id DESC" });
		// priority 列は high・middle・low の文字列なので、そのまま並べると辞書順（high → low → middle）になる。
		// FIELD で、高 → 中 → 低 の順にする
		SORTS.put("priority", new String[] { "優先度が高い順", "FIELD(priority, 'high', 'middle', 'low'), deadline ASC, task_id ASC" });
		SORTS.put("created_desc", new String[] { "登録が新しい順", "task_id DESC" });
	}

	// 状態の選択肢：画面に送る値 → 画面に出す名前
	private static final Map<String, String> STATUSES = new LinkedHashMap<>();
	static {
		STATUSES.put("all", "すべて");
		STATUSES.put("incomplete", "未完了");
		STATUSES.put("completed", "完了");
	}

	// 優先度の選択肢：画面に送る値 → 画面に出す名前（値は、DBの priority 列と同じ）
	private static final Map<String, String> PRIORITIES = new LinkedHashMap<>();
	static {
		PRIORITIES.put("all", "すべて");
		PRIORITIES.put("high", "高");
		PRIORITIES.put("middle", "中");
		PRIORITIES.put("low", "低");
	}

	/** 条件を指定しないときの既定の値（期限が近い順・すべての状態・すべての優先度） */
	public static final TaskQuery DEFAULT = new TaskQuery("deadline_asc", "all", "all");

	private final String sort;
	private final String status;
	private final String priority;

	private TaskQuery(String sort, String status, String priority) {
		this.sort = sort;
		this.status = status;
		this.priority = priority;
	}

	/**
	 * ofメソッド
	 * 画面から受け取った値から条件を作る。選択肢に無い値は、既定の値にする
	 * @param sort 並び順
	 * @param status 状態
	 * @param priority 優先度
	 * @return 条件
	 */
	public static TaskQuery of(String sort, String status, String priority) {
		return new TaskQuery(
				SORTS.containsKey(sort) ? sort : DEFAULT.sort,
				STATUSES.containsKey(status) ? status : DEFAULT.status,
				PRIORITIES.containsKey(priority) ? priority : DEFAULT.priority);
	}

	// ---- 画面（JSP）で使う ----

	public String getSort() {
		return sort;
	}

	public String getStatus() {
		return status;
	}

	public String getPriority() {
		return priority;
	}

	/**
	 * getQueryStringメソッド
	 * ページ番号のリンクや、完了の切り替え後のリダイレクトで、今の条件を引き継ぐためのクエリ文字列（#20）
	 * 値は選択肢（英小文字と _ だけ）から選んだものなので、URLエンコードしなくてもそのまま使える
	 * @return 例："sort=priority&status=incomplete&priority=all"
	 */
	public String getQueryString() {
		return "sort=" + sort + "&status=" + status + "&priority=" + priority;
	}

	/** 並び順の選択肢（値 → 画面に出す名前） */
	public static Map<String, String> sortOptions() {
		Map<String, String> options = new LinkedHashMap<>();
		SORTS.forEach((key, value) -> options.put(key, value[0]));
		return options;
	}

	/** 状態の選択肢（値 → 画面に出す名前） */
	public static Map<String, String> statusOptions() {
		return new LinkedHashMap<>(STATUSES);
	}

	/** 優先度の選択肢（値 → 画面に出す名前） */
	public static Map<String, String> priorityOptions() {
		return new LinkedHashMap<>(PRIORITIES);
	}

	// ---- SQL（TasksDAO）で使う ----

	/**
	 * orderByメソッド
	 * @return ORDER BY の内容（選択肢ごとに決めておいた文字列だけを返す）
	 */
	public String orderBy() {
		return SORTS.get(sort)[1];
	}

	/**
	 * completedFilterメソッド
	 * @return 完了だけならtrue、未完了だけならfalse、絞り込まないならnull
	 */
	public Boolean completedFilter() {
		switch (status) {
		case "completed":
			return Boolean.TRUE;
		case "incomplete":
			return Boolean.FALSE;
		default:
			return null;
		}
	}

	/**
	 * priorityFilterメソッド
	 * @return 絞り込む優先度（high・middle・low）。絞り込まないならnull
	 */
	public String priorityFilter() {
		return "all".equals(priority) ? null : priority;
	}
}
