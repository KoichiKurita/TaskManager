/**
 * Pagination.java
 * タスク一覧のページ分け（ページング）の計算（#20）
 *
 * 1ページに表示する件数（PAGE_SIZE）と、条件に合うタスクの件数から、
 *   ・表示するページ（画面から受け取った page。おかしな値は1ページ目、ページ数を超える値は最後のページ）
 *   ・SQLの LIMIT・OFFSET に渡す値
 *   ・画面に出す「全N件中 ○〜○件目」「前へ」「次へ」「ページ番号」
 * を計算する。DBやServletを使わないので、JUnitでテストできる
 */
package model;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public final class Pagination {

	/** 1ページに表示するタスクの件数 */
	public static final int PAGE_SIZE = 10;

	/** 現在のページの前後に、ページ番号のリンクを何ページ分出すか */
	private static final int LINK_RANGE = 2;

	/** ページ番号として受け付ける形（数字だけ・9桁まで。"+1"・"-1"・"1.5"・全角数字などは受け付けない） */
	private static final Pattern PAGE_PATTERN = Pattern.compile("[0-9]{1,9}");

	private final int page;
	private final int totalPages;
	private final int totalCount;
	private final int pageSize;

	private Pagination(int page, int totalPages, int totalCount, int pageSize) {
		this.page = page;
		this.totalPages = totalPages;
		this.totalCount = totalCount;
		this.pageSize = pageSize;
	}

	/**
	 * ofメソッド
	 * @param pageParam 画面から受け取ったページ番号（null・おかしな値は1ページ目）
	 * @param totalCount 条件に合うタスクの件数
	 * @return ページ分けの計算結果
	 */
	public static Pagination of(String pageParam, int totalCount) {
		return of(pageParam, totalCount, PAGE_SIZE);
	}

	/** 1ページの件数を指定する（テスト用） */
	static Pagination of(String pageParam, int totalCount, int pageSize) {
		// 0件でも、1ページ目（空のページ）は表示する
		int totalPages = Math.max(1, (totalCount + pageSize - 1) / pageSize);
		// ページ数を超える値は、最後のページにする
		// （最後のページのタスクを完了にして、未完了の絞り込みから消えたときなどに、空のページを出さないため）
		int page = Math.min(parsePage(pageParam), totalPages);
		return new Pagination(page, totalPages, totalCount, pageSize);
	}

	/**
	 * parsePageメソッド
	 * 画面から受け取ったページ番号を数値にする
	 * @param value リクエストパラメータの値
	 * @return 1以上のページ番号（数字でない値・0・null は1）
	 */
	public static int parsePage(String value) {
		if (value == null || !PAGE_PATTERN.matcher(value).matches()) {
			return 1;
		}
		return Math.max(1, Integer.parseInt(value));
	}

	// ---- SQL（TasksDAO）で使う ----

	/** LIMIT に渡す値（1ページの件数） */
	public int getLimit() {
		return pageSize;
	}

	/** OFFSET に渡す値（前のページまでの件数） */
	public int getOffset() {
		return (page - 1) * pageSize;
	}

	// ---- 画面（JSP）で使う ----

	public int getPage() {
		return page;
	}

	public int getTotalPages() {
		return totalPages;
	}

	public int getTotalCount() {
		return totalCount;
	}

	/** このページの最初のタスクが、全体の何件目か（0件なら0） */
	public int getFrom() {
		return totalCount == 0 ? 0 : getOffset() + 1;
	}

	/** このページの最後のタスクが、全体の何件目か */
	public int getTo() {
		return Math.min(getOffset() + pageSize, totalCount);
	}

	/** 前のページがあるか（JSPでは ${pagination.hasPrevious}） */
	public boolean isHasPrevious() {
		return page > 1;
	}

	/** 次のページがあるか（JSPでは ${pagination.hasNext}） */
	public boolean isHasNext() {
		return page < totalPages;
	}

	/** リンクを出すページ番号（現在のページの前後 LINK_RANGE ページ分） */
	public List<Integer> getPageNumbers() {
		List<Integer> numbers = new ArrayList<>();
		for (int i = Math.max(1, page - LINK_RANGE); i <= Math.min(totalPages, page + LINK_RANGE); i++) {
			numbers.add(i);
		}
		return numbers;
	}
}
