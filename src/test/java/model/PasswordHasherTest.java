/**
 * PasswordHasherTest.java
 * PasswordHasher（パスワードのハッシュ化と照合）のテスト
 * DBに接続しないので、mvn test でそのまま実行できる
 */
package model;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PasswordHasherTest {

	@Test
	@DisplayName("ハッシュ化したパスワードと、同じパスワードで照合できる")
	void hashAndVerify() {
		String stored = PasswordHasher.hash("Passw0rd!");
		assertTrue(PasswordHasher.verify("Passw0rd!", stored));
	}

	@Test
	@DisplayName("違うパスワード（1文字違い・大文字小文字の違い・空文字・null）では照合できない")
	void wrongPassWord() {
		String stored = PasswordHasher.hash("Passw0rd!");
		assertFalse(PasswordHasher.verify("Passw0rd?", stored), "1文字違い");
		assertFalse(PasswordHasher.verify("passw0rd!", stored), "大文字小文字の違い");
		assertFalse(PasswordHasher.verify("", stored), "空文字");
		assertFalse(PasswordHasher.verify(null, stored), "null");
	}

	@Test
	@DisplayName("同じパスワードでも、ソルトが毎回違うので、ハッシュ値は毎回変わる")
	void saltIsRandom() {
		String a = PasswordHasher.hash("Passw0rd!");
		String b = PasswordHasher.hash("Passw0rd!");
		assertNotEquals(a, b);
		assertTrue(PasswordHasher.verify("Passw0rd!", a));
		assertTrue(PasswordHasher.verify("Passw0rd!", b));
	}

	@Test
	@DisplayName("保存形式は pbkdf2_sha256$600000$ソルト$ハッシュ値 で、DBの列 char(200) に収まる")
	void format() {
		String stored = PasswordHasher.hash("Passw0rd!");
		String[] parts = stored.split("\\$");
		assertEquals(4, parts.length);
		assertEquals("pbkdf2_sha256", parts[0]);
		assertEquals("600000", parts[1]);
		assertTrue(stored.length() <= 200, "長さ " + stored.length());
		assertTrue(PasswordHasher.isCurrentFormat(stored));
	}

	@Test
	@DisplayName("壊れた値・旧方式の値では、例外にならずに照合に失敗する")
	void brokenValue() {
		assertFalse(PasswordHasher.verify("Passw0rd!", null), "null");
		assertFalse(PasswordHasher.verify("Passw0rd!", "old-format-hash-value"), "旧方式の値");
		assertFalse(PasswordHasher.verify("Passw0rd!", "pbkdf2_sha256$abc$AAAA$AAAA"), "回数が数字でない");
		assertFalse(PasswordHasher.verify("Passw0rd!", "pbkdf2_sha256$1000$***$***"), "Base64でない");
	}

	@Test
	@DisplayName("新方式でない値・回数が少ない値は保存し直しが必要。今の設定の値は不要")
	void needsRehash() {
		assertTrue(PasswordHasher.needsRehash("old-format-hash-value"), "新方式でない値");
		assertTrue(PasswordHasher.needsRehash("pbkdf2_sha256$1000$AAAA$AAAA"), "回数が少ない値");
		assertFalse(PasswordHasher.needsRehash(PasswordHasher.hash("Passw0rd!")), "今の設定の値");
	}
}
