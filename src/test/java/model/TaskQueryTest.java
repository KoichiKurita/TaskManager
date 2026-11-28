/**
 * TaskQueryTest.java
 * TaskQuery（タスク一覧の並び替え・絞り込みの条件）のテスト
 */
package model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class TaskQueryTest {

	@Test
	@DisplayName("何も指定しなければ、期限が近い順・すべての状態・すべての優先度")
	void defaults() {
		TaskQuery query = TaskQuery.of(null, null, null);
		assertEquals("deadline_asc", query.getSort());
		assertEquals("deadline ASC, task_id ASC", query.orderBy());
		assertNull(query.completedFilter());
		assertNull(query.priorityFilter());
	}

	@Test
	@DisplayName("並び順ごとに、決めておいた ORDER BY を使う（優先度は FIELD で 高→中→低）")
	void orderBy() {
		assertEquals("deadline DESC, task_id DESC", TaskQuery.of("deadline_desc", null, null).orderBy());
		assertEquals("FIELD(priority, 'high', 'middle', 'low'), deadline ASC, task_id ASC", TaskQuery.of("priority", null, null).orderBy());
		assertEquals("task_id DESC", TaskQuery.of("created_desc", null, null).orderBy());
	}

	@Test
	@DisplayName("状態で絞り込む（完了・未完了・すべて）")
	void status() {
		assertEquals(Boolean.TRUE, TaskQuery.of(null, "completed", null).completedFilter());
		assertEquals(Boolean.FALSE, TaskQuery.of(null, "incomplete", null).completedFilter());
		assertNull(TaskQuery.of(null, "all", null).completedFilter());
	}

	@Test
	@DisplayName("優先度で絞り込む（high・middle・low。all は絞り込まない）")
	void priority() {
		assertEquals("high", TaskQuery.of(null, null, "high").priorityFilter());
		assertEquals("middle", TaskQuery.of(null, null, "middle").priorityFilter());
		assertEquals("low", TaskQuery.of(null, null, "low").priorityFilter());
		assertNull(TaskQuery.of(null, null, "all").priorityFilter());
	}

	@ParameterizedTest(name = "「{0}」")
	@ValueSource(strings = { "deadline", "DEADLINE_ASC", "deadline_asc; DROP TABLE tasks", "(SELECT SLEEP(5))", "task_id", "" })
	@DisplayName("選択肢に無い並び順（SQLの断片を含む）は、既定の並び順になり、SQLには入らない")
	void unknownSort(String sort) {
		TaskQuery query = TaskQuery.of(sort, null, null);
		assertEquals("deadline_asc", query.getSort());
		assertEquals("deadline ASC, task_id ASC", query.orderBy());
	}

	@Test
	@DisplayName("選択肢に無い状態・優先度は、絞り込まない")
	void unknownFilters() {
		TaskQuery query = TaskQuery.of(null, "done' OR '1'='1", "urgent");
		assertEquals("all", query.getStatus());
		assertEquals("all", query.getPriority());
		assertNull(query.completedFilter());
		assertNull(query.priorityFilter());
	}

	@Test
	@DisplayName("画面に出す選択肢は、決めた順番で並ぶ")
	void options() {
		assertEquals(List.of("deadline_asc", "deadline_desc", "priority", "created_desc"), List.copyOf(TaskQuery.sortOptions().keySet()));
		assertEquals(List.of("all", "incomplete", "completed"), List.copyOf(TaskQuery.statusOptions().keySet()));
		assertEquals(List.of("all", "high", "middle", "low"), List.copyOf(TaskQuery.priorityOptions().keySet()));
	}

	@Test
	@DisplayName("ページのリンクで条件を引き継ぐクエリ文字列は、選択肢の値だけでできている")
	void queryString() {
		assertEquals("sort=deadline_asc&status=all&priority=all", TaskQuery.DEFAULT.getQueryString());
		assertEquals("sort=priority&status=incomplete&priority=high", TaskQuery.of("priority", "incomplete", "high").getQueryString());
		assertEquals("sort=deadline_asc&status=all&priority=all", TaskQuery.of("x&page=9", "<script>", "high\r\nSet-Cookie: a=b").getQueryString());
	}

	// ---- キーワード検索（#70） ----

	@Test
	@DisplayName("キーワードが無い・空白だけなら、探さない")
	void noKeyword() {
		assertEquals("", TaskQuery.DEFAULT.getKeyword());
		assertNull(TaskQuery.DEFAULT.keywordPattern());
		assertNull(TaskQuery.of(null, null, null, null).keywordPattern());
		assertNull(TaskQuery.of(null, null, null, " \u3000\t ").keywordPattern());
		assertEquals("sort=deadline_asc&status=all&priority=all", TaskQuery.of(null, null, null, "  ").getQueryString());
	}

	@Test
	@DisplayName("キーワードの前後の空白（全角も）を取り除き、「含む」で探す")
	void keyword() {
		TaskQuery q = TaskQuery.of(null, null, null, "\u3000 会議 ");
		assertEquals("会議", q.getKeyword());
		assertEquals("%会議%", q.keywordPattern());
	}

	@Test
	@DisplayName("LIKE で特別な意味を持つ % _ ! は、! を付けてただの文字として探す")
	void likeEscape() {
		assertEquals("%10!%%", TaskQuery.of(null, null, null, "10%").keywordPattern());
		assertEquals("%a!_b%", TaskQuery.of(null, null, null, "a_b").keywordPattern());
		assertEquals("%!!注意%", TaskQuery.of(null, null, null, "!注意").keywordPattern());
	}

	@Test
	@DisplayName("HTML特殊文字は、そのまま探す（入力のまま保存しているため。#78）")
	void htmlCharacters() {
		assertEquals("%a&b%", TaskQuery.of(null, null, null, "a&b").keywordPattern());
		assertEquals("%<b>%", TaskQuery.of(null, null, null, "<b>").keywordPattern());
		assertEquals("%\"'%", TaskQuery.of(null, null, null, "\"'").keywordPattern());
	}

	@Test
	@DisplayName("キーワードは50文字まで（絵文字の途中で切らない）")
	void keywordMaxLength() {
		String fifty = "あ".repeat(50);
		assertEquals(fifty, TaskQuery.of(null, null, null, fifty + "いう").getKeyword());
		String emoji = "\uD83D\uDE00".repeat(51);	// 1文字が2つの char でできている絵文字を51文字
		String kept = TaskQuery.of(null, null, null, emoji).getKeyword();
		assertEquals(50, kept.codePointCount(0, kept.length()));
		assertEquals(100, kept.length());
	}

	@Test
	@DisplayName("クエリ文字列では、キーワードをURLエンコードする")
	void keywordQueryString() {
		assertEquals("sort=priority&status=all&priority=all&keyword=%E4%BC%9A%E8%AD%B0",
				TaskQuery.of("priority", null, null, "会議").getQueryString());
		assertEquals("sort=deadline_asc&status=all&priority=all&keyword=%22%3E%3Cscript%3E",
				TaskQuery.of(null, null, null, "\"><script>").getQueryString());
	}
}
