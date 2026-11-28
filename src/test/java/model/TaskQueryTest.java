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
}
