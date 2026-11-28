/**
 * PaginationTest.java
 * Pagination（タスク一覧のページ分け）のテスト
 */
package model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PaginationTest {

	@Test
	@DisplayName("1ページは10件")
	void pageSize() {
		assertEquals(10, Pagination.PAGE_SIZE);
		assertEquals(10, Pagination.of(null, 100).getLimit());
	}

	@Test
	@DisplayName("ページ数は、件数を1ページの件数で割って切り上げる（0件でも1ページ）")
	void totalPages() {
		assertEquals(1, Pagination.of(null, 0).getTotalPages());
		assertEquals(1, Pagination.of(null, 10).getTotalPages());
		assertEquals(2, Pagination.of(null, 11).getTotalPages());
		assertEquals(3, Pagination.of(null, 25).getTotalPages());
	}

	@Test
	@DisplayName("25件の3ページ目は、21〜25件目（OFFSET 20）")
	void lastPage() {
		Pagination p = Pagination.of("3", 25);
		assertEquals(3, p.getPage());
		assertEquals(20, p.getOffset());
		assertEquals(21, p.getFrom());
		assertEquals(25, p.getTo());
		assertTrue(p.isHasPrevious());
		assertFalse(p.isHasNext());
	}

	@Test
	@DisplayName("1ページ目は、前へが無く、次へがある")
	void firstPage() {
		Pagination p = Pagination.of("1", 25);
		assertEquals(0, p.getOffset());
		assertEquals(1, p.getFrom());
		assertEquals(10, p.getTo());
		assertFalse(p.isHasPrevious());
		assertTrue(p.isHasNext());
	}

	@Test
	@DisplayName("0件なら、0〜0件目で、前へ・次へは無い")
	void empty() {
		Pagination p = Pagination.of(null, 0);
		assertEquals(1, p.getPage());
		assertEquals(0, p.getFrom());
		assertEquals(0, p.getTo());
		assertFalse(p.isHasPrevious());
		assertFalse(p.isHasNext());
	}

	@Test
	@DisplayName("ページ数を超えるページは、最後のページにする")
	void overLastPage() {
		assertEquals(3, Pagination.of("4", 25).getPage());
		assertEquals(3, Pagination.of("999999999", 25).getPage());
		assertEquals(1, Pagination.of("2", 0).getPage());
	}

	// 表示名を「」で囲む（値が空文字のとき、表示名が空になってエラーになるため）
	@ParameterizedTest(name = "「{0}」")
	@ValueSource(strings = { "", "0", "-1", "+2", "1.5", "abc", "２", "2 ", "1 OR 1=1", "9999999999" })
	@DisplayName("数字でない値・0・10桁以上は、1ページ目にする")
	void invalid(String value) {
		assertEquals(1, Pagination.parsePage(value));
		assertEquals(1, Pagination.of(value, 100).getPage());
	}

	@Test
	@DisplayName("ページ番号が無い場合も、1ページ目にする")
	void missing() {
		assertEquals(1, Pagination.parsePage(null));
	}

	@Test
	@DisplayName("ページ番号のリンクは、現在のページの前後2ページ分")
	void pageNumbers() {
		assertEquals(List.of(1, 2, 3), Pagination.of("1", 100).getPageNumbers());
		assertEquals(List.of(3, 4, 5, 6, 7), Pagination.of("5", 100).getPageNumbers());
		assertEquals(List.of(8, 9, 10), Pagination.of("10", 100).getPageNumbers());
		assertEquals(List.of(1), Pagination.of(null, 0).getPageNumbers());
	}
}
