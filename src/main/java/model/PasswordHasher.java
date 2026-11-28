/**
 * PasswordHasher.java
 * パスワードのハッシュ化と照合を行うクラス
 *
 * 方式：PBKDF2（PBKDF2WithHmacSHA256。JDK標準のため外部ライブラリは不要）
 *   ・ユーザーごとに16バイトの乱数（ソルト）を作り、同じパスワードでも別のハッシュ値になるようにする
 *   ・ハッシュ計算を60万回繰り返し、総当たりで元のパスワードを探すのに時間がかかるようにする
 *     （OWASP Password Storage Cheat Sheet の推奨値）
 *
 * DBへの保存形式（1つの文字列に、照合に必要な情報をすべて含める）
 *   pbkdf2_sha256$繰り返し回数$ソルト(Base64)$ハッシュ値(Base64)
 *   例）pbkdf2_sha256$600000$q3Jz...$X0bA...
 *   繰り返し回数を値の中に持つので、将来回数を増やしても、古い値のまま照合できる
 *
 * 旧方式（SHA系のハッシュを1回だけ計算する方式）は、全ユーザーを新方式に移行したため、照合のコードを削除した。
 * 新方式以外の値は、照合に必ず失敗する。
 */
package model;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public final class PasswordHasher {

	private static final String PREFIX = "pbkdf2_sha256";
	private static final String KDF = "PBKDF2WithHmacSHA256";
	private static final int ITERATIONS = 600_000;	// 繰り返し回数
	private static final int SALT_BYTES = 16;		// ソルトの長さ（128ビット）
	private static final int HASH_BITS = 256;		// ハッシュ値の長さ（256ビット）

	private static final SecureRandom RANDOM = new SecureRandom();

	// 存在しないユーザーIDでログインされたときの照合に使う、ダミーのハッシュ値
	// （ユーザーが存在しないときだけ速く応答すると、応答時間からユーザーIDの有無を推測されるため）
	private static final String DUMMY_HASH = hash("dummy-password-for-timing");

	// インスタンスを作らせない（static メソッドだけのクラス）
	private PasswordHasher() {}

	/**
	 * hashメソッド
	 * パスワードを新方式でハッシュ化する
	 * @param passWord パスワード
	 * @return DBに保存する文字列（pbkdf2_sha256$回数$ソルト$ハッシュ値）
	 */
	public static String hash(String passWord) {
		byte[] salt = new byte[SALT_BYTES];
		RANDOM.nextBytes(salt);
		byte[] hash = pbkdf2(passWord, salt, ITERATIONS);
		Base64.Encoder b64 = Base64.getEncoder().withoutPadding();
		return PREFIX + "$" + ITERATIONS + "$" + b64.encodeToString(salt) + "$" + b64.encodeToString(hash);
	}

	/**
	 * verifyメソッド
	 * パスワードが、DBに保存されている新方式のハッシュ値と一致するか確認する
	 * @param passWord 入力されたパスワード
	 * @param stored DBに保存されている文字列
	 * @return 一致すればtrue（形式が正しくない場合もfalse）
	 */
	public static boolean verify(String passWord, String stored) {
		if (passWord == null || !isCurrentFormat(stored)) {
			return false;
		}
		String[] parts = stored.trim().split("\\$");
		try {
			int iterations = Integer.parseInt(parts[1]);
			byte[] salt = Base64.getDecoder().decode(parts[2]);
			byte[] expected = Base64.getDecoder().decode(parts[3]);
			byte[] actual = pbkdf2(passWord, salt, iterations);
			// 比較にかかる時間から内容を推測されないよう、MessageDigest.isEqual で比較する
			return MessageDigest.isEqual(expected, actual);
		} catch (IllegalArgumentException e) {
			// 回数が数字でない、Base64として正しくない、など
			return false;
		}
	}

	/**
	 * verifyDummyメソッド
	 * 存在しないユーザーIDでログインされたときに呼び出し、実在するユーザーと同じだけ時間をかける
	 */
	public static void verifyDummy(String passWord) {
		verify(passWord == null ? "" : passWord, DUMMY_HASH);
	}

	/**
	 * isCurrentFormatメソッド
	 * 新方式（pbkdf2_sha256$回数$ソルト$ハッシュ値）の形式かどうか
	 */
	public static boolean isCurrentFormat(String stored) {
		return stored != null && stored.trim().startsWith(PREFIX + "$") && stored.trim().split("\\$").length == 4;
	}

	/**
	 * needsRehashメソッド
	 * 保存し直したほうがよいか（新方式の形式でない、または繰り返し回数が今の設定より少ない）
	 */
	public static boolean needsRehash(String stored) {
		if (!isCurrentFormat(stored)) {
			return true;
		}
		try {
			return Integer.parseInt(stored.trim().split("\\$")[1]) < ITERATIONS;
		} catch (NumberFormatException e) {
			return true;
		}
	}

	// ---- 内部で使うメソッド ----

	private static byte[] pbkdf2(String passWord, byte[] salt, int iterations) {
		PBEKeySpec spec = new PBEKeySpec(passWord.toCharArray(), salt, iterations, HASH_BITS);
		try {
			SecretKeyFactory factory = SecretKeyFactory.getInstance(KDF);
			return factory.generateSecret(spec).getEncoded();
		} catch (GeneralSecurityException e) {
			// JDK標準のアルゴリズムなので、通常は発生しない
			throw new IllegalStateException("パスワードのハッシュ化に失敗しました", e);
		} finally {
			spec.clearPassword();	// メモリ上のパスワードを消す
		}
	}
}
