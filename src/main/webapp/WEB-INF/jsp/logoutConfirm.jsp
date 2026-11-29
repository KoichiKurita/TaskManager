<%-- 
	logoutConfirm.jsp
	ログアウト完了ページのViewファイル
 --%>

<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8"%>
<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<%@ include file="/WEB-INF/jsp/commonHead.jspf" %>
<title>ログアウト - タスク管理アプリ</title>
</head>
<body>
	<h1>タスク管理アプリ　ログアウト</h1>
	
	<p>ログアウトしますか？</p>
	
	<%-- データを変更する操作はPOSTで送り、CSRF対策のトークンを付ける --%>
	<form action="LogoutServlet" method="post" class="inline-form">
		<input type="hidden" name="action" value="logout">
		<input type="hidden" name="csrfToken" value="${sessionScope.csrfToken}">
		<button type="submit">はい</button>
	</form>
	<button onclick="location.href='MainMenuServlet'">いいえ</button>
	
	<br>
	
	<%-- フッター  --%>
	<jsp:include page="footer.jsp"></jsp:include>
</body>
</html>
