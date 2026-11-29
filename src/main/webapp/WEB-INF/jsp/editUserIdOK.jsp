<%--
	editUserIdOK.jsp
	ユーザID変更完了ページのViewファイル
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

	<h1>ユーザID変更完了</h1>

	<p>ユーザIDを「<c:out value="${sessionScope.user.userId}" />」に変更しました。次回から、新しいユーザIDでログインしてください。</p>

	<p><a href="UserMenuServlet">ユーザ管理メニューへ戻る</a></p>
	<p><a href="TaskMenuServlet">タスク管理メニューへ</a></p>

	<%-- フッター  --%>
	<jsp:include page="footer.jsp"></jsp:include>

</body>
</html>
