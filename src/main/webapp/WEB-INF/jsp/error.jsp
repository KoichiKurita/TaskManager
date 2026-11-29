<%--
	error.jsp
	共通のエラーページのViewファイル（ErrorPageServlet からフォワードされる）
	例外の内容やサーバーの情報は表示しない
 --%>

<%@ page language="java" contentType="text/html; charset=UTF-8"
    pageEncoding="UTF-8"%>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>

<!DOCTYPE html>
<html>
<head>
<meta charset="UTF-8">
<%@ include file="/WEB-INF/jsp/commonHead.jspf" %>
<title><c:out value="${errorTitle}" /> - タスク管理アプリ</title>
</head>
<body>

	<h1><c:out value="${errorTitle}" /></h1>

	<p><c:out value="${errorMessage}" /></p>

	<p><small>（エラーコード：<c:out value="${errorStatus}" />）</small></p>

	<%-- どのURLで表示されても戻れるように、アプリの先頭（コンテキストパス）からのリンクにする --%>
	<p><a href="${pageContext.request.contextPath}/TopPageServlet">トップページへ戻る</a></p>

	<%-- フッター  --%>
	<jsp:include page="footer.jsp"></jsp:include>

</body>
</html>
