/**
 * TaskTest.java
 * Task の残り日数の計算のテスト
 */
package model;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class TaskTest {

	@Test
	@DisplayName("11月29日から12月31日までは32日（以前は「1か月と2日」を 1×12＋2＝14日 と計算していた）")
	void acrossMonth() {
		assertEquals(32, Task.daysBetween(LocalDate.of(2026, 11, 29), LocalDate.of(2026, 12, 31)));
	}

	@Test
	@DisplayName("期限が今日なら0日、明日なら1日")
	void todayAndTomorrow() {
		assertEquals(0, Task.daysBetween(LocalDate.of(2026, 11, 29), LocalDate.of(2026, 11, 29)));
		assertEquals(1, Task.daysBetween(LocalDate.of(2026, 11, 29), LocalDate.of(2026, 11, 30)));
	}

	@Test
	@DisplayName("期限を過ぎていればマイナス")
	void overdue() {
		assertEquals(-1, Task.daysBetween(LocalDate.of(2026, 11, 29), LocalDate.of(2026, 11, 28)));
		assertEquals(-30, Task.daysBetween(LocalDate.of(2026, 11, 29), LocalDate.of(2026, 10, 30)));
	}

	@Test
	@DisplayName("年をまたいでも、正しく数える")
	void acrossYear() {
		assertEquals(3, Task.daysBetween(LocalDate.of(2026, 12, 30), LocalDate.of(2027, 1, 2)));
	}

	@Test
	@DisplayName("うるう年の2月29日も数える（2028年は366日）")
	void leapYear() {
		assertEquals(2, Task.daysBetween(LocalDate.of(2028, 2, 28), LocalDate.of(2028, 3, 1)));
		assertEquals(366, Task.daysBetween(LocalDate.of(2028, 1, 1), LocalDate.of(2029, 1, 1)));
		assertEquals(365, Task.daysBetween(LocalDate.of(2026, 1, 1), LocalDate.of(2027, 1, 1)));
	}

	@Test
	@DisplayName("Task を作ると、今日から期限までの日数が入る（40日後：いつ実行しても月をまたぐ）")
	void taskHasDaysLeft() {
		LocalDate deadline = LocalDate.now().plusDays(40);
		Date date = Date.from(deadline.atStartOfDay(ZoneId.systemDefault()).toInstant());
		assertEquals(40, new Task("aliceuser01", "タスク", "内容", date, "高").getDaysLeft());
	}

	@Test
	@DisplayName("新しく作ったタスクは未完了。DBから読み込んだタスクは、完了／未完了の状態を持つ（#18）")
	void completed() {
		assertFalse(new Task("aliceuser01", "タスク", "内容", new Date(), "高").isCompleted(), "新しいタスク");
		assertTrue(new Task(1, "aliceuser01", "タスク", "内容", new Date(), "高", true).isCompleted(), "完了");
		assertFalse(new Task(1, "aliceuser01", "タスク", "内容", new Date(), "高", false).isCompleted(), "未完了");
	}

	@Test
	@DisplayName("期限が無くても、例外にならない（残り日数は0。入力チェックでエラーにする）")
	void noDeadline() {
		assertEquals(0, new Task("aliceuser01", "タスク", "内容", null, "高").getDaysLeft());
	}
}
