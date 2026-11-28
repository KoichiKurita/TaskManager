/**
 * User.java
 * ユーザー情報を格納するEntityモデルクラス(JavaBeans)
 *
 * パスワードの扱い
 *   ・このクラスでは、パスワードのハッシュ化を行わない（ハッシュ化は PasswordHasher が行う）
 *   ・パスワードを持つのは、画面から入力された直後の処理（ログイン・登録・変更）の間だけにする
 *   ・ログイン中のユーザー情報としてセッションに保存するときは、withoutPassWord() で
 *     パスワードを持たないコピーを作って保存する（平文のパスワードをセッションに残さない）
 */
package model;

import java.io.Serializable;

public class User implements Serializable {
	private static final long serialVersionUID = 1L;

	private String userId;		// ユーザーID
	private String passWord;	// パスワード（入力直後の処理の間だけ持つ。セッションに保存するときはnull）

	public User() {}

	/**
	 * パスワードを持たないユーザー情報（ログイン中のユーザーとしてセッションに保存する用）
	 * @param userId ユーザーID
	 */
	public User(String userId) {
		this.userId = userId;
	}

	/**
	 * 入力されたユーザーIDとパスワードを持つユーザー情報（ログイン・登録・変更の処理用）
	 * @param userId ユーザーID
	 * @param passWord パスワード（平文）
	 */
	public User(String userId, String passWord) {
		this.userId = userId;
		this.passWord = passWord;
	}

	public String getUserId() {
		return userId;
	}

	public String getPassWord() {
		return passWord;
	}

	/**
	 * withoutPassWordメソッド
	 * パスワードを持たないコピーを返す（ログイン中のユーザーとしてセッションに保存する用）
	 * @return パスワードを持たないユーザー情報
	 */
	public User withoutPassWord() {
		return new User(this.userId);
	}
}
