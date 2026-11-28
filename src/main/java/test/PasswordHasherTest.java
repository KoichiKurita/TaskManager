/**
 * PasswordHasherTest.java
 * PasswordHasher（パスワードのハッシュ化と照合）のテストを行う
 * DBに接続しないので、そのまま実行できる
 */
package test;

import model.PasswordHasher;

public class PasswordHasherTest {

	private static int failed = 0;

	/**
	 * メインメソッド
	 * @param args
	 */
	public static void main(String[] args) {
		testHashAndVerify();
		testWrongPassWord();
		testSaltIsRandom();
		testFormat();
		testBrokenValue();
		testNeedsRehash();

		System.out.println(failed == 0 ? "すべて成功しました" : failed + "件失敗しました");
	}

	// ハッシュ化したパスワードと、同じパスワードで照合できる
	public static void testHashAndVerify() {
		String stored = PasswordHasher.hash("Passw0rd!");
		check("testHashAndVerify", PasswordHasher.verify("Passw0rd!", stored));
	}

	// 違うパスワードでは照合できない（1文字違い・大文字小文字の違い・空文字・null）
	public static void testWrongPassWord() {
		String stored = PasswordHasher.hash("Passw0rd!");
		check("testWrongPassWord(1文字違い)", !PasswordHasher.verify("Passw0rd?", stored));
		check("testWrongPassWord(大文字小文字)", !PasswordHasher.verify("passw0rd!", stored));
		check("testWrongPassWord(空文字)", !PasswordHasher.verify("", stored));
		check("testWrongPassWord(null)", !PasswordHasher.verify(null, stored));
	}

	// 同じパスワードでも、ソルトが毎回違うので、ハッシュ値は毎回変わる（どちらでも照合できる）
	public static void testSaltIsRandom() {
		String a = PasswordHasher.hash("Passw0rd!");
		String b = PasswordHasher.hash("Passw0rd!");
		check("testSaltIsRandom(値が違う)", !a.equals(b));
		check("testSaltIsRandom(両方照合できる)", PasswordHasher.verify("Passw0rd!", a) && PasswordHasher.verify("Passw0rd!", b));
	}

	// 保存形式：pbkdf2_sha256$600000$ソルト$ハッシュ値（DBの列 char(200) に収まる長さ）
	public static void testFormat() {
		String stored = PasswordHasher.hash("Passw0rd!");
		String[] parts = stored.split("\\$");
		System.out.println("  例：" + stored + "（" + stored.length() + "文字）");
		check("testFormat", parts.length == 4 && parts[0].equals("pbkdf2_sha256") && parts[1].equals("600000")
				&& stored.length() <= 200 && PasswordHasher.isCurrentFormat(stored));
	}

	// 壊れた値・旧方式の値では照合に失敗する（例外にならない）
	public static void testBrokenValue() {
		check("testBrokenValue(null)", !PasswordHasher.verify("Passw0rd!", null));
		check("testBrokenValue(旧方式)", !PasswordHasher.verify("Passw0rd!", "old-format-hash-value"));
		check("testBrokenValue(回数が数字でない)", !PasswordHasher.verify("Passw0rd!", "pbkdf2_sha256$abc$AAAA$AAAA"));
		check("testBrokenValue(Base64でない)", !PasswordHasher.verify("Passw0rd!", "pbkdf2_sha256$1000$***$***"));
	}

	// 旧方式・回数が少ない値は保存し直しが必要。今の設定の値は不要
	public static void testNeedsRehash() {
		check("testNeedsRehash(旧方式)", PasswordHasher.needsRehash("old-format-hash-value"));
		check("testNeedsRehash(回数が少ない)", PasswordHasher.needsRehash("pbkdf2_sha256$1000$AAAA$AAAA"));
		check("testNeedsRehash(今の設定)", !PasswordHasher.needsRehash(PasswordHasher.hash("Passw0rd!")));
	}

	private static void check(String name, boolean ok) {
		System.out.println(name + "：" + (ok ? "成功しました" : "失敗しました"));
		if (!ok) {
			failed++;
		}
	}
}
