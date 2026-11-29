<%--
	editUserIdForm.jsp
	ユーザID変更の入力ページのViewファイル
 --%>

<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>

<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<%@ include file="/WEB-INF/jsp/commonHead.jspf" %>
<title>ユーザID変更 - タスク管理アプリ</title>
</head>
<body>

	<h1>ユーザID変更</h1>

	<p>今のユーザID：<c:out value="${sessionScope.user.userId}" /></p>

	<%-- データを変更する操作はPOSTで送り、CSRF対策のトークンを付ける --%>
	<form action="EditUserIdServlet" method="post">
		<input type="hidden" name="action" value="edit">
		<input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">

		<label for="new-user-ID">
			新しいユーザID<span class="error-message">（必須）</span>：
			<input type="text" name="new-user-ID" id="new-user-ID" value="<c:out value='${newUserId}' />" autocomplete="username" required>
		</label>
		<br>
		<span class="error-message">※半角英数字と「-」「_」で8文字以上50文字以下</span><br>
		<br>

		<label for="pass-word">
			今のパスワード<span class="error-message">（必須）</span>：
			<input type="password" name="pass-word" id="pass-word" autocomplete="current-password" required>
		</label>
		<br>

		<%-- 入力チェック・本人確認・重複の確認のエラーメッセージ --%>
		<c:forEach var="errorMessage" items="${errorMessages}">
			<span class="error-message"><c:out value="${errorMessage}" /></span><br>
		</c:forEach>

		<br>
		<button type="submit">変更する</button>
	</form>

	<br>
	<p><a href="UserMenuServlet">変更せずに、ユーザ管理メニューへ戻る</a></p>

	<%-- フッター  --%>
	<jsp:include page="footer.jsp"></jsp:include>

</body>
</html>
