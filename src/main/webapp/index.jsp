<%@ page language="java" contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%--
	index.jsp
	アプリのURL（/TaskManager/）を開いたときに、トップページ（TopPageServlet）へ移動する（#87）

	・URLの最後が / だけのとき、Tomcat は index.html・index.htm・index.jsp を探して表示する（ウェルカムファイル）。
	  以前はどれも無かったので、/TaskManager/ を開くと「ページが見つかりません（404）」になっていた。
	・ここでは画面を出さずに、トップページへリダイレクトする。
	  <c:redirect> は、URLの先頭にアプリのパス（/TaskManager）を付けてくれる。
--%>
<c:redirect url="/TopPageServlet" />
