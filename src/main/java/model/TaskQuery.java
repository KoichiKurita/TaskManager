/**
 * TaskQuery.java
 * タスク一覧の並び替え・絞り込み・キーワード検索の条件（#19・#70）
 *
 * 画面から受け取った値（sort・status・priority）は、決めておいた選択肢（許可リスト）にあるものだけを使い、
 * それ以外の値（おかしな値・SQLの断片など）は、既定の値にする。
 *
 * SQLインジェクションへの対策
 *   ・絞り込みの値（完了／未完了・優先度）は、PreparedStatement の ? で渡す
 *   ・並び替え（ORDER BY）には ? が使えない（列名や ASC・DESC は「値」ではないため）。
 *     そこで、受け取った文字列はSQLに入れず、選択肢ごとに決めておいた ORDER BY の文字列から選ぶ
 *
 * キーワード検索（#70）
 *   ・キーワードは自由な文字列なので、許可リストは使えない。PreparedStatement の ? で LIKE に渡す
 *   ・LIKE では % と _ が「何でもよい文字」の意味になるので、! を付けて「ただの文字」に戻す（ESCAPE '!'）
 *   ・タスク名・タスク内容は入力のまま保存している（#78）ので、キーワードもそのまま探す
 */
package model;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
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

	/** キーワードの最大の文字数（長すぎる入力を受け付けないため） */
	public static final int KEYWORD_MAX_LENGTH = 50;

	/** 条件を指定しないときの既定の値（期限が近い順・すべての状態・すべての優先度・キーワードなし） */
	public static final TaskQuery DEFAULT = new TaskQuery("deadline_asc", "all", "all", "");

	private final String sort;
	private final String status;
	private final String priority;
	private final String keyword;	// 前後の空白を取り除いたキーワード（無ければ空文字）。画面に出すときは c:out でエスケープする

	private TaskQuery(String sort, String status, String priority, String keyword) {
		this.sort = sort;
		this.status = status;
		this.priority = priority;
		this.keyword = keyword;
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
		return of(sort, status, priority, null);
	}

	/**
	 * ofメソッド（キーワードつき。#70）
	 * @param sort 並び順
	 * @param status 状態
	 * @param priority 優先度
	 * @param keyword キーワード（前後の空白は取り除き、KEYWORD_MAX_LENGTH 文字より後ろは切り捨てる。null・空白だけなら探さない）
	 * @return 条件
	 */
	public static TaskQuery of(String sort, String status, String priority, String keyword) {
		return new TaskQuery(
				SORTS.containsKey(sort) ? sort : DEFAULT.sort,
				STATUSES.containsKey(status) ? status : DEFAULT.status,
				PRIORITIES.containsKey(priority) ? priority : DEFAULT.priority,
				normalizeKeyword(keyword));
	}

	/** キーワードの前後の空白（全角の空白も含む）を取り除き、長すぎる分を切り捨てる */
	private static String normalizeKeyword(String keyword) {
		if (keyword == null) {
			return "";
		}
		String k = keyword.strip();
		if (k.codePointCount(0, k.length()) > KEYWORD_MAX_LENGTH) {
			// 絵文字など、2つの char で1文字になるもの（サロゲートペア）の途中で切らないよう、文字（コードポイント）の数で数える
			k = k.substring(0, k.offsetByCodePoints(0, KEYWORD_MAX_LENGTH));
		}
		return k;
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

	public String getKeyword() {
		return keyword;
	}

	/**
	 * getQueryStringメソッド
	 * ページ番号のリンクや、完了の切り替え後のリダイレクトで、今の条件を引き継ぐためのクエリ文字列（#20）
	 * sort・status・priority は選択肢（英小文字と _ だけ）から選んだものなので、そのまま使える。
	 * keyword は自由な文字列なので、URLエンコードする（& や = や改行が、URLの区切りやヘッダーとして読まれないように。#70）
	 * @return 例："sort=priority&status=incomplete&priority=all&keyword=%E4%BC%9A%E8%AD%B0"
	 */
	public String getQueryString() {
		String query = "sort=" + sort + "&status=" + status + "&priority=" + priority;
		if (!keyword.isEmpty()) {
			query += "&keyword=" + URLEncoder.encode(keyword, StandardCharsets.UTF_8);
		}
		return query;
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

	/**
	 * keywordPatternメソッド（#70）
	 * LIKE に渡す値を作る（SQLの ESCAPE '!' と組み合わせて使う）
	 *   1. LIKE で特別な意味を持つ ! % _ の前に ! を付けて、ただの文字として探す（! 自身を先に置き換える）
	 *   2. 前後に % を付けて、「含む」で探す
	 * @return 例：キーワードが「10%」なら "%10!%%"。キーワードが無ければnull（探さない）
	 */
	public String keywordPattern() {
		if (keyword.isEmpty()) {
			return null;
		}
		String escaped = keyword.replace("!", "!!").replace("%", "!%").replace("_", "!_");
		return "%" + escaped + "%";
	}
}
