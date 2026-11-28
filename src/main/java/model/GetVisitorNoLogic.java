/**
 * GetVisitorNoLogic.java
 * 訪問者番号（通算何人目の訪問者か）を取得するBOクラス
 *
 * 同じブラウザからの2回目以降のアクセスでは、初回と同じ番号を返す。
 * （同一人物かどうかは、ブラウザのCookieに保存した訪問者IDで判定する）
 */
package model;

import dao.VisitorsDAO;

public class GetVisitorNoLogic {

	/**
	 * executeメソッド
	 * 訪問者IDに対応する訪問者番号を取得する。未登録の訪問者IDであれば新しく登録する。
	 * @param visitorId 訪問者ID（UUID文字列）
	 * @return 訪問者番号（DBエラーの場合はnull）
	 */
	public Integer execute(String visitorId) {
		VisitorsDAO dao = new VisitorsDAO();

		// 登録済みの訪問者なら、その番号を返す（＝同一人物は同じ番号）
		Integer visitorNo = dao.findVisitorNo(visitorId);
		if (visitorNo != null) {
			return visitorNo;
		}

		// 未登録の訪問者なら、新しく登録して採番された番号を返す
		visitorNo = dao.registerVisitor(visitorId);
		if (visitorNo != null) {
			return visitorNo;
		}

		// 登録に失敗した場合：同じ訪問者IDで同時にアクセスがあり、
		// 一瞬先に別のリクエストが登録した（visitor_idのUNIQUE制約違反）可能性があるため、もう一度検索する
		return dao.findVisitorNo(visitorId);
	}
}
