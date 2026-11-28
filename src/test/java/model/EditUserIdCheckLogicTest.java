/**
 * EditUserIdCheckLogicTest.java
 * EditUserIdCheckLogic（ユーザIDの変更の入力チェック）のテスト
 */
package model;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class EditUserIdCheckLogicTest {

	private final EditUserIdCheckLogic logic = new EditUserIdCheckLogic();

	@Test
	@DisplayName("新規登録と同じ条件を満たす、今と違うユーザIDは、エラーにならない")
	void valid() {
		assertEquals(List.of(), logic.execute("aliceuser01", "alice-new_02"));
	}

	@Test
	@DisplayName("今のユーザIDと同じなら、エラーになる")
	void sameAsCurrent() {
		assertTrue(logic.execute("aliceuser01", "aliceuser01").contains("※今のユーザIDと同じです。新しいユーザIDを入力してください"));
	}

	@Test
	@DisplayName("大文字・小文字だけの変更は、エラーにならない")
	void caseOnlyChange() {
		assertEquals(List.of(), logic.execute("aliceuser01", "AliceUser01"));
	}

	@Test
	@DisplayName("新規登録と同じ入力チェックを行う（文字数・使える文字・未入力）")
	void sameRulesAsRegistration() {
		assertTrue(logic.execute("aliceuser01", "short").contains("※ユーザIDは8文字以上で入力してください"), "7文字以下");
		assertTrue(logic.execute("aliceuser01", "alice@example").contains(
				"※ユーザIDは半角英数字と「-」「_」だけで入力してください（空白・ほかの記号・全角文字は使えません）"), "記号");
		assertTrue(logic.execute("aliceuser01", null).contains("※ユーザIDは8文字以上で入力してください"), "null");
	}

	@Test
	@DisplayName("大文字・小文字だけの変更なら、重複の確認をしない（DBでは自分自身が見つかるため）。それ以外は確認する")
	void needsDuplicateCheck() {
		assertFalse(EditUserIdCheckLogic.needsDuplicateCheck("aliceuser01", "AliceUser01"), "大文字・小文字だけ");
		assertTrue(EditUserIdCheckLogic.needsDuplicateCheck("aliceuser01", "bobuser0001"), "違うユーザID");
		assertTrue(EditUserIdCheckLogic.needsDuplicateCheck("aliceuser01", null), "null");
	}
}
