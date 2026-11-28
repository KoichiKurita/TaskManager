/**
 * LoginAttemptLimiter.java
 * ログインの失敗回数を数え、失敗が続いたときに一時的にログインを制限するクラス
 *
 * 目的：パスワードの総当たり（ブルートフォース攻撃）を防ぐ
 *
 * 制限のしかた（2種類を組み合わせる）
 *   ・ユーザーID単位：同じユーザーIDで15分以内に5回失敗すると、そのユーザーIDを15分間ロックする
 *     （1つのアカウントのパスワードを、たくさんのIPアドレスから試す攻撃への対策）
 *   ・IPアドレス単位：同じIPアドレスから15分以内に20回失敗すると、そのIPアドレスを15分間ロックする
 *     （1つのIPアドレスから、たくさんのユーザーIDを試す攻撃への対策）
 *
 * 設計上の注意
 *   ・存在しないユーザーIDも、存在するユーザーIDと同じように数えてロックする
 *     （ロックされるかどうかで、ユーザーIDの有無を推測されないようにする）
 *   ・ロックは一時的なもの（15分）にする。永久にロックすると、攻撃者がわざと失敗するだけで、
 *     正しい利用者をログインできなくできてしまうため
 *   ・回数はメモリ上で数える。Tomcatを再起動すると数え直しになるが、このアプリは1台のTomcatで
 *     動いているので、DBに保存しなくても制限として機能する
 *   ・DBの照合順序は大文字・小文字を区別しないため（Alice と alice は同じユーザー）、
 *     ユーザーIDは小文字にそろえてから数える
 */
package model;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

public final class LoginAttemptLimiter {

	public static final int MAX_FAILURES_PER_USER = 5;		// ユーザーID単位の上限（回）
	public static final int MAX_FAILURES_PER_IP = 20;		// IPアドレス単位の上限（回）
	public static final long WINDOW_MILLIS = 15 * 60 * 1000L;	// 失敗を数える期間（15分）
	public static final long LOCK_MILLIS = 15 * 60 * 1000L;	// ロックする時間（15分）

	// 記録が増えすぎたら、期限切れの記録を掃除する（メモリを使いすぎないように）
	private static final int CLEANUP_THRESHOLD = 10_000;

	// アプリ全体で1つだけ使うインスタンス
	private static final LoginAttemptLimiter INSTANCE = new LoginAttemptLimiter(System::currentTimeMillis);

	// 1つのユーザーID（またはIPアドレス）の失敗の記録
	// 書き換えは Map.compute の中だけで行う（同じキーの compute は同時に1つずつ実行される）。
	// 読み取りは compute の外からも行うので、volatile にして最新の値が見えるようにする
	private static final class Record {
		final long windowStart;			// 数え始めた時刻
		volatile int failures;			// 失敗した回数
		volatile long lockedUntil;		// この時刻までロックする（0ならロックしていない）

		Record(long now) {
			this.windowStart = now;
		}
	}

	private final Map<String, Record> users = new ConcurrentHashMap<>();
	private final Map<String, Record> ips = new ConcurrentHashMap<>();
	private final LongSupplier clock;	// 現在時刻（テストでは時刻を進められるようにする）

	/**
	 * コンストラクタ（テスト用。アプリでは getInstance() を使う）
	 * @param clock 現在時刻（ミリ秒）を返す関数
	 */
	public LoginAttemptLimiter(LongSupplier clock) {
		this.clock = clock;
	}

	/**
	 * getInstanceメソッド
	 * @return アプリ全体で共有するインスタンス
	 */
	public static LoginAttemptLimiter getInstance() {
		return INSTANCE;
	}

	/**
	 * remainingLockSecondsメソッド
	 * ユーザーIDかIPアドレスのどちらかがロック中なら、ロックが解けるまでの秒数を返す
	 * @param userId ユーザーID
	 * @param ip 接続元のIPアドレス
	 * @return ロック中なら残りの秒数（1以上）、ロックしていなければ0
	 */
	public long remainingLockSeconds(String userId, String ip) {
		long now = clock.getAsLong();
		long until = Math.max(lockedUntil(users, userKey(userId), now), lockedUntil(ips, ip, now));
		return until > now ? (until - now + 999) / 1000 : 0;
	}

	/**
	 * recordFailureメソッド
	 * ログインの失敗を記録する。上限に達したらロックする
	 * @param userId ユーザーID
	 * @param ip 接続元のIPアドレス
	 */
	public void recordFailure(String userId, String ip) {
		long now = clock.getAsLong();
		cleanupIfNeeded(now);
		count(users, userKey(userId), MAX_FAILURES_PER_USER, now);
		count(ips, ip, MAX_FAILURES_PER_IP, now);
	}

	/**
	 * recordSuccessメソッド
	 * ログインに成功したら、そのユーザーIDの失敗の記録を消す
	 * （IPアドレスの記録は消さない。成功したアカウントを使って、ほかのアカウントを試せないように）
	 * @param userId ユーザーID
	 */
	public void recordSuccess(String userId) {
		users.remove(userKey(userId));
	}

	// ---- 内部で使うメソッド ----

	// ユーザーIDを、数えるためのキーにする（小文字にそろえる）
	private static String userKey(String userId) {
		return userId == null ? "" : userId.toLowerCase(Locale.ROOT);
	}

	private static long lockedUntil(Map<String, Record> map, String key, long now) {
		if (key == null) {
			return 0;
		}
		Record r = map.get(key);
		return r == null ? 0 : r.lockedUntil;
	}

	private static void count(Map<String, Record> map, String key, int max, long now) {
		if (key == null) {
			return;
		}
		// compute は、同じキーに対して同時に1つずつ実行される（同時のログインでも数え漏れがない）
		map.compute(key, (k, r) -> {
			if (r == null || isExpired(r, now)) {
				r = new Record(now);	// 初めての失敗、または前の記録の期限が切れた：数え直す
			}
			r.failures++;
			if (r.failures >= max && r.lockedUntil == 0) {
				r.lockedUntil = now + LOCK_MILLIS;	// 上限に達した：ロックする
			}
			return r;
		});
	}

	// 期限切れ：ロックした記録はロックが解けたら、ロックしていない記録は数える期間が過ぎたら
	private static boolean isExpired(Record r, long now) {
		long until = r.lockedUntil;
		return until != 0 ? until <= now : now - r.windowStart >= WINDOW_MILLIS;
	}

	private void cleanupIfNeeded(long now) {
		if (users.size() + ips.size() < CLEANUP_THRESHOLD) {
			return;
		}
		users.values().removeIf(r -> isExpired(r, now));
		ips.values().removeIf(r -> isExpired(r, now));
	}
}
