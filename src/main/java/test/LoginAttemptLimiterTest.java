/**
 * LoginAttemptLimiterTest.java
 * LoginAttemptLimiter（ログインの試行回数の制限）と ClientIp（利用者のIPアドレス）のテストを行う
 * DBに接続せず、時刻も自由に進められるので、15分待たずにロックの解除まで確認できる
 */
package test;

import model.ClientIp;
import model.LoginAttemptLimiter;

public class LoginAttemptLimiterTest {

	private static int failed = 0;
	private static long now = 1_000_000L;	// テスト用の時計（ミリ秒）
	private static final long MINUTE = 60 * 1000L;

	/**
	 * メインメソッド
	 * @param args
	 */
	public static void main(String[] args) {
		testUserLock();
		testOtherUserNotAffected();
		testIgnoreCase();
		testSuccessResetsUser();
		testLockExpires();
		testWindowExpires();
		testIpLock();
		testClientIp();

		System.out.println(failed == 0 ? "すべて成功しました" : failed + "件失敗しました");
	}

	private static LoginAttemptLimiter newLimiter() {
		return new LoginAttemptLimiter(() -> now);
	}

	// 同じユーザーIDで5回失敗すると、ロックされる（4回まではロックされない）
	public static void testUserLock() {
		LoginAttemptLimiter l = newLimiter();
		for (int i = 1; i <= 4; i++) {
			l.recordFailure("aliceuser01", "203.0.113." + i);	// 毎回違うIPアドレスから
		}
		check("testUserLock(4回まではロックしない)", l.remainingLockSeconds("aliceuser01", "203.0.113.99") == 0);
		l.recordFailure("aliceuser01", "203.0.113.5");
		long sec = l.remainingLockSeconds("aliceuser01", "203.0.113.99");
		check("testUserLock(5回でロックする)", sec > 0);
		check("testUserLock(残り時間は15分)", sec == 15 * 60);
	}

	// ほかのユーザーIDは、ロックされない
	public static void testOtherUserNotAffected() {
		LoginAttemptLimiter l = newLimiter();
		for (int i = 1; i <= 5; i++) {
			l.recordFailure("aliceuser01", "203.0.113." + i);
		}
		check("testOtherUserNotAffected", l.remainingLockSeconds("bobuser0001", "198.51.100.1") == 0);
	}

	// 大文字・小文字を変えても、同じユーザーIDとして数える（DBでは同じユーザーになるため）
	public static void testIgnoreCase() {
		LoginAttemptLimiter l = newLimiter();
		String[] ids = { "aliceuser01", "ALICEUSER01", "AliceUser01", "aliceUSER01", "AlIcEuSeR01" };
		for (int i = 0; i < ids.length; i++) {
			l.recordFailure(ids[i], "203.0.113." + i);
		}
		check("testIgnoreCase", l.remainingLockSeconds("aliceuser01", "198.51.100.1") > 0);
	}

	// ログインに成功すると、そのユーザーIDの失敗の回数は0に戻る
	public static void testSuccessResetsUser() {
		LoginAttemptLimiter l = newLimiter();
		for (int i = 1; i <= 4; i++) {
			l.recordFailure("aliceuser01", "203.0.113." + i);
		}
		l.recordSuccess("aliceuser01");
		l.recordFailure("aliceuser01", "203.0.113.9");
		check("testSuccessResetsUser", l.remainingLockSeconds("aliceuser01", "198.51.100.1") == 0);
	}

	// ロックは15分で解ける。解けた後は、また5回まで試せる
	public static void testLockExpires() {
		LoginAttemptLimiter l = newLimiter();
		for (int i = 1; i <= 5; i++) {
			l.recordFailure("aliceuser01", "203.0.113." + i);
		}
		now += 14 * MINUTE;
		check("testLockExpires(14分後はロック中)", l.remainingLockSeconds("aliceuser01", "198.51.100.1") == 60);
		now += 1 * MINUTE;
		check("testLockExpires(15分後に解ける)", l.remainingLockSeconds("aliceuser01", "198.51.100.1") == 0);
		l.recordFailure("aliceuser01", "203.0.113.9");
		check("testLockExpires(解けた後は数え直す)", l.remainingLockSeconds("aliceuser01", "198.51.100.1") == 0);
	}

	// 15分より前の失敗は数えない（ゆっくり間違えても、ロックされない）
	public static void testWindowExpires() {
		LoginAttemptLimiter l = newLimiter();
		for (int i = 1; i <= 4; i++) {
			l.recordFailure("aliceuser01", "203.0.113." + i);
		}
		now += 16 * MINUTE;
		l.recordFailure("aliceuser01", "203.0.113.5");
		check("testWindowExpires", l.remainingLockSeconds("aliceuser01", "198.51.100.1") == 0);
	}

	// 同じIPアドレスから20回失敗すると、そのIPアドレスはロックされる（ユーザーIDが毎回違っても）
	public static void testIpLock() {
		LoginAttemptLimiter l = newLimiter();
		for (int i = 1; i <= 19; i++) {
			l.recordFailure("guessuser" + i, "203.0.113.7");
		}
		check("testIpLock(19回まではロックしない)", l.remainingLockSeconds("bobuser0001", "203.0.113.7") == 0);
		l.recordFailure("guessuser20", "203.0.113.7");
		check("testIpLock(20回でロックする)", l.remainingLockSeconds("bobuser0001", "203.0.113.7") > 0);
		check("testIpLock(ほかのIPアドレスは使える)", l.remainingLockSeconds("bobuser0001", "198.51.100.1") == 0);
	}

	// 利用者のIPアドレス：信用できるプロキシからのときだけ、X-Forwarded-For の末尾を使う
	public static void testClientIp() {
		check("testClientIp(ヘッダーなし)", "203.0.113.5".equals(ClientIp.resolve("203.0.113.5", null)));
		check("testClientIp(Apache経由)", "203.0.113.5".equals(ClientIp.resolve("127.0.0.1", "203.0.113.5")));
		check("testClientIp(偽の値の後ろに本当の値)", "203.0.113.5".equals(ClientIp.resolve("127.0.0.1", "198.51.100.9, 203.0.113.5")));
		check("testClientIp(直接届いたリクエストのヘッダーは無視)", "203.0.113.5".equals(ClientIp.resolve("203.0.113.5", "198.51.100.9")));
		check("testClientIp(IPv6)", "2001:db8::1".equals(ClientIp.resolve("::1", "2001:db8::1")));
		check("testClientIp(おかしな値は無視)", "127.0.0.1".equals(ClientIp.resolve("127.0.0.1", "<script>")));
	}

	private static void check(String name, boolean ok) {
		System.out.println(name + "：" + (ok ? "成功しました" : "失敗しました"));
		if (!ok) {
			failed++;
		}
	}
}
