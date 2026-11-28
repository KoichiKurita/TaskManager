/**
 * LoginLogic.java
 * ログイン（ユーザーIDとパスワードの照合）を実行するBOクラス
 *
 * 照合の流れ
 *   1. DBから、ユーザーIDに対応する保存済みのハッシュ値を取得する
 *   2. ユーザーが存在しない、または保存されている値が新方式（PBKDF2）の形式でない場合は、
 *      ダミーのハッシュ値で同じだけ計算してから失敗にする
 *      （応答時間の差から、ユーザーIDが登録済みかどうかを推測されないようにする）
 *   3. 新方式で照合する。繰り返し回数が今の設定より少なければ、今の設定で保存し直す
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

		if (!PasswordHasher.isCurrentFormat(stored)) {
			// ユーザーが存在しない（null）、または新方式の形式でない（旧方式の値など）：
			// 実在するユーザーと同じだけ時間をかけてから失敗にする
			PasswordHasher.verifyDummy(user.getPassWord());
			return false;
		}

		boolean ok = PasswordHasher.verify(user.getPassWord(), stored);
		if (ok && PasswordHasher.needsRehash(stored)) {
			// 繰り返し回数を増やした場合などは、今の設定で保存し直す
			dao.editPassWord(user);
		}
		return ok;
	}
}
