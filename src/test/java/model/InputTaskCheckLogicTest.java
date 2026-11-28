/**
 * InputTaskCheckLogicTest.java
 * InputTaskCheckLogic（タスクの入力チェック）のテスト
 */
package model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Date;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class InputTaskCheckLogicTest {

	private final InputTaskCheckLogic logic = new InputTaskCheckLogic();

	@Test
	@DisplayName("タスク名が50文字以下で、期限があれば、エラーにならない")
	void valid() {
		assertEquals(List.of(), logic.execute(new Task("aliceuser01", "あ".repeat(50), "内容", new Date(), "高")));
	}

	@Test
	@DisplayName("タスク名が51文字以上なら、エラーになる")
	void titleTooLong() {
		assertTrue(logic.execute(new Task("aliceuser01", "あ".repeat(51), "内容", new Date(), "高"))
				.contains("※タスク名は50文字以下で入力してください"));
	}

	@Test
	@DisplayName("期限が無ければ（未入力・日付として正しくない値）、エラーになる")
	void noDeadline() {
		assertTrue(logic.execute(new Task("aliceuser01", "タスク", "内容", null, "高"))
				.contains("※期限を入力してください"));
	}
}
