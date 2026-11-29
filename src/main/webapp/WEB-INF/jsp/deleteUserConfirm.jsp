<%--
	deleteUserConfirm.jsp
	ユーザー削除の確認ページのViewファイル（今のパスワードを入力してもらう）
 --%>

<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>

<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<%@ include file="/WEB-INF/jsp/commonHead.jspf" %>
<title>ユーザー削除 - タスク管理アプリ</title>
</head>
<body>

	<h1>ユーザー削除確認画面</h1>

	<p><c:out value="${sessionScope.user.userId}" />さんのアカウントを削除します。</p>
	<p class="error-message">登録したタスクも、すべて削除されます。削除したアカウントとタスクは、元に戻せません。</p>

	<p>本人確認のため、今のパスワードを入力してください。</p>

	<%-- データを変更する操作はPOSTで送り、CSRF対策のトークンを付ける --%>
	<form action="DeleteUserServlet" method="post">
		<input type="hidden" name="action" value="delete">
		<input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">

		<label for="pass-word">
			今のパスワード<span class="error-message">（必須）</span>：
			<input type="password" name="pass-word" id="pass-word" autocomplete="current-password" required>
		</label>
		<br>

		<%-- パスワードが違う場合などのエラーメッセージ --%>
		<c:if test="${errorMessage != null}">
			<span class="error-message"><c:out value="${errorMessage}" /></span><br>
		</c:if>

		<br>
		<button type="submit">削除する</button>
	</form>

	<br>
	<p><a href="UserMenuServlet">削除せずに、ユーザ管理メニューへ戻る</a></p>

	<%-- フッター  --%>
	<jsp:include page="footer.jsp"></jsp:include>

</body>
</html>
