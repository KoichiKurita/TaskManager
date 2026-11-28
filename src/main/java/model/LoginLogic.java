/**
 * LoginLogic.java
 * ログイン（ユーザーIDとパスワードの照合）を実行するBOクラス
 *
 * 照合の流れ
 *   1. DBから、ユーザーIDに対応する保存済みのハッシュ値を取得する
 *   2. ユーザーが存在しない場合も、ダミーのハッシュ値で同じだけ計算してから失敗にする
 *      （応答時間の差から、ユーザーIDが登録済みかどうかを推測されないようにする）
 *   3. 新方式（PBKDF2）なら、そのまま照合する
 *   4. 旧方式なら、旧方式で照合する。成功したら、その場で新方式で保存し直す（既存ユーザーの移行）
 */
package model;

import dao.UsersDAO;

public class LoginLogic {

	/**
	 * executeメソッド
	 * ログイン処理を行う
	 * @param user 入力されたユーザーIDとパスワード
	 * @return ログイン結果（照合に成功したらtrue）
	 */
	public boolean execute(User user) {
		UsersDAO dao = new UsersDAO();
		String stored = dao.findPassWordHash(user.getUserId());

		if (stored == null) {
			// ユーザーが存在しない：実在するユーザーと同じだけ時間をかけてから失敗にする
			PasswordHasher.verifyDummy(user.getPassWord());
			return false;
		}

		if (PasswordHasher.isCurrentFormat(stored)) {
			// 新方式で保存されている場合
			boolean ok = PasswordHasher.verify(user.getPassWord(), stored);
			if (ok && PasswordHasher.needsRehash(stored)) {
				// 繰り返し回数を増やした場合などは、今の設定で保存し直す
				dao.editPassWord(user);
			}
			return ok;
		}

		// 旧方式で保存されている場合（PBKDF2に移行する前に登録・変更されたユーザー）
		boolean ok = PasswordHasher.verifyLegacy(user.getUserId(), user.getPassWord(), stored);
		if (ok) {
			// ログインに成功した＝正しいパスワードが分かっているので、新方式で保存し直す
			boolean migrated = dao.editPassWord(user);
			System.out.println("パスワードを新方式に移行しました：" + user.getUserId() + "（" + (migrated ? "成功" : "失敗") + "）");
		}
		return ok;
	}
}
