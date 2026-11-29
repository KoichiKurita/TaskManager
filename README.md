# TaskManager（タスク管理アプリ）

Java（Servlet / JSP）で作った、タスク管理のWebアプリです。
さくらのVPS（AlmaLinux 9）で公開・運用しています。

**公開URL：** https://ik1-128-70577.vs.sakura.ne.jp/TaskManager/

Phase1〜4 の作業は、GitHub の Issue・マイルストーン・リリースで管理しています。
最初は機能を作るだけの学習用アプリでした。それを、セキュリティ・品質・運用まで含めて、実際に使い続けられるサービスに育てました。

| Phase | リリース | テーマ |
|---|---|---|
| Phase1 | v1.2.0 | セキュリティ（パスワードのハッシュ化・CSRF・XSS・認可・DBユーザーの権限など） |
| Phase2 | v1.3.0 | 品質と運用の土台（JUnit・ログ・コネクションプール・エラーページ・systemd・SELinux など） |
| Phase3 | v1.4.0 | 機能追加（ユーザーの削除・ID変更、タスクの完了・並び替え・絞り込み・ページング） |
| Phase4 | v1.5.0 | 運用強化と使いやすさ（バックアップ・死活監視・検索・期限の表示・スマホ対応） |

---

## 画面

| メインメニュー | タスク一覧 | タスク一覧（スマホ） |
|---|---|---|
| ![メインメニュー](docs/images/main-menu.png) | ![タスク一覧](docs/images/task-menu.png) | ![タスク一覧（スマホ）](docs/images/task-menu-mobile.png) |

## 主な機能

**ユーザー**
- 新規登録・ログイン・ログアウト
- パスワードの変更・ユーザーIDの変更・アカウントの削除（どれも、今のパスワードで本人確認をする）

**タスク**
- 登録・編集・削除（入力画面 → 確認画面 → 完了の流れ）
- 完了／未完了の切り替え
- 一覧の並び替え（期限・優先度・登録順）と絞り込み（状態・優先度）
- キーワード検索（タスク名・タスク内容）
- ページング（1ページ10件。条件を引き継いでページを移動できる）
- 残り日数と優先度の色分け
- メインメニューに、期限切れ・3日以内に期限が来るタスクを表示

**運用**
- `/health`：アプリとDBの状態、動いているバージョン・コミットを返す

## 使っている技術

| 分類 | 技術 |
|---|---|
| 言語・フレームワーク | Java 17、Servlet 4.0、JSP、JSTL |
| アプリケーションサーバー | Apache Tomcat 9（systemd で管理） |
| Webサーバー | Apache httpd（HTTPS。証明書は Let's Encrypt / certbot で自動更新） |
| データベース | MySQL 8、HikariCP（コネクションプール） |
| ログ | SLF4J + Logback（journald に記録） |
| ビルド・テスト | Maven、JUnit 5 |
| CI/CD・監視 | GitHub Actions |
| 開発環境 | Docker Compose（Tomcat + MySQL）、WSL（Ubuntu）、VS Code |
| サーバー | さくらのVPS、AlmaLinux 9（SELinux：enforcing） |

## 構成図

```mermaid
flowchart LR
    user["利用者<br>（ブラウザ・スマホ）"]

    subgraph vps["さくらのVPS（AlmaLinux 9 / SELinux enforcing）"]
        apache["Apache httpd<br>HTTPS（certbot）"]
        tomcat["Tomcat 9<br>TaskManager.war<br>（systemd）"]
        mysql[("MySQL 8<br>links_prog_exercise")]
        backup["DBバックアップ<br>（systemd timer・毎日4時）"]
        journald["journald<br>（ログ）"]
    end

    subgraph github["GitHub"]
        repo["リポジトリ"]
        cicd["GitHub Actions<br>CI/CD"]
        monitor["GitHub Actions<br>死活監視（30分ごと）"]
    end

    user -- "HTTPS" --> apache
    apache -- "リバースプロキシ<br>（127.0.0.1:8080）" --> tomcat
    tomcat -- "JDBC（HikariCP）" --> mysql
    backup -- "mysqldump" --> mysql
    tomcat -. "ログ" .-> journald

    repo -- "PR・マージ" --> cicd
    cicd -- "SSHでデプロイ<br>（失敗したら自動で戻す）" --> tomcat
    monitor -- "/health と証明書を確認<br>（異常ならメール）" --> apache
```

## ER図

```mermaid
erDiagram
    users ||--o{ tasks : "持つ"

    users {
        string user_id PK "ユーザーID（英数字・_・-、8〜50文字）"
        string pass_word "パスワードのハッシュ値（PBKDF2）"
    }

    tasks {
        int task_id PK "タスクID（自動採番）"
        string user_id "持ち主のユーザーID"
        string title "タスク名（50文字まで）"
        text contents "タスク内容"
        date deadline "期限"
        string priority "優先度（high・middle・low）"
        tinyint completed "完了なら1、未完了なら0"
    }

    visitors {
        int visitor_no PK "訪問者番号（何人目か）"
        string visitor_id UK "訪問者ID（CookieのUUID）"
        datetime first_visited_at "初回訪問日時"
    }

    schema_migrations {
        string version PK "実行したマイグレーション（V4 など）"
        datetime applied_at "実行した日時"
    }
```

- `tasks.user_id` は `users.user_id` に対応します。ユーザーIDの変更・アカウントの削除では、`users` と `tasks` を1つのトランザクションでまとめて書き換え・削除します。
- DBの変更は `db/migration/` のSQL（V2〜V4）で行います。V4 からは、実行した記録を `schema_migrations` に残し、2回目の実行は止まるようにしています。

## セキュリティ対策

| 脅威 | 対策 |
|---|---|
| パスワードの漏えい | PBKDF2（HMAC-SHA256・60万回・ソルト付き）でハッシュ化して保存。平文では保存しない |
| パスワードの総当たり | ログイン・パスワード変更・ユーザーID変更・アカウント削除で、失敗が続いたら一時的に受け付けを止める（ユーザーごとに5回・IPアドレスごとに20回、15分） |
| SQLインジェクション | すべて PreparedStatement で値を渡す。並び順（ORDER BY）は許可リストから選ぶ。キーワード検索は LIKE の特別な文字（`%`・`_`）を打ち消す |
| XSS（クロスサイトスクリプティング） | 画面に出すときに `<c:out>` でエスケープする（保存は入力のまま）。セッションのCookieは HttpOnly |
| CSRF（なりすましの操作） | データを変える操作は POST だけで受け付け、セッションごとのトークンを確かめる（CsrfTokenFilter） |
| 他人のデータの操作 | タスクの取得・変更・削除は、必ず「タスクID と ログイン中のユーザーID」の両方で絞り込む |
| ログインしていない人の操作 | LoginCheckFilter で、ログインが必要な画面をすべて守る |
| セッションの乗っ取り | ログイン時にセッションIDを変える（セッション固定攻撃の対策）。Cookie は HttpOnly・Secure・SameSite=Lax。URLにセッションIDを入れない。30分で期限切れ |
| オープンリダイレクト・ヘッダーの書き換え | リダイレクト先は固定し、付ける値は許可リストの値・数字・URLエンコードした値だけにする |
| 入力値 | ユーザーIDは許可リスト（`[A-Za-z0-9_-]`、8〜50文字）。パスワードは長さ（8〜20文字）・文字の種類（半角英数記号）を確かめる |
| エラーからの情報漏えい | 独自のエラー画面を出し、例外の内容やサーバーのバージョンを表示しない（Tomcat・Apache とも） |
| DBの権限 | アプリ用のDBユーザーは必要な権限だけ。バックアップ用のユーザーは読み取りだけ。DBの接続情報はリポジトリに入れず、サーバーの設定ファイルに置く |
| サーバー | SSHは既定以外のポートで待ち受ける。SELinux を enforcing で運用。Tomcat は専用ユーザーと systemd の守りの設定（NoNewPrivileges・ProtectSystem など）で動かす |
| デプロイ | GitHub Actions は、デプロイ専用のユーザー（SSHの鍵で接続）で、デプロイ用のスクリプトを実行する。スクリプトは引数（コミットID）の形を確かめてから動く |

## 運用

| 項目 | 内容 |
|---|---|
| CI/CD | PRでテストとビルド。mainへのマージで本番に自動デプロイ。新しいWARが `/health` で正常にならなければ、自動で前のWARに戻す |
| 死活監視 | GitHub Actions が30分ごとに `/health` とHTTPS証明書の残り日数（14日未満で異常）を確かめ、異常があればメールで通知 |
| バックアップ | systemd timer で毎日4時に mysqldump。14日分を保持。確認用のDBに戻して、戻せることを確かめるスクリプトあり |
| ログ | アプリとTomcatのログは journald に記録（3か月・500MBまで保持） |
| プロセス管理 | Tomcat は systemd で管理し、異常終了したら自動で再起動 |

## テスト

- **JUnit：** 167件。入力チェック・パスワードのハッシュ・試行回数の制限・並び替えと検索の条件・ページング・期限の振り分けなど。コードの書き方の決まり（`System.out` を使わない・JSPに `style` を書かない など）も、テストで確かめています。
- **確認スクリプト（`tools/*.sh`）：** ローカルのDocker環境で、実際に画面を操作して確かめます。ログイン・認可・CSRF・セッション・パスワード・エスケープ・並び替え・検索・ページング・スマホ表示などがあります。PRでは、作る前に「まだできないこと」をスクリプトで確かめてから作ります。

## ローカルで動かす

必要なもの：Docker（Docker Compose）

```bash
git clone https://github.com/KoichiKurita/TaskManager.git
cd TaskManager
docker compose up -d --build
```

ブラウザで http://localhost:8080/TaskManager/ を開きます。DBの中身（テーブル）は、初回の起動のときに `db/init/` のSQLで作られます。

```bash
# テスト（JUnit）を実行する（Maven は Docker の中で動くので、パソコンに入れる必要はありません）
bash tools/test.sh

# 確認スクリプトを実行する（例）
bash tools/login-check.sh
```

## ディレクトリ構成

```
TaskManager/
├── src/main/java/
│   ├── servlet/    画面ごとの処理（コントローラー）
│   ├── model/      入力チェック・業務の処理（BO）とデータのクラス
│   ├── dao/        DBの読み書き・コネクションプール
│   ├── filter/     文字コード・ログインの確認・CSRF対策など、全画面に共通の処理
│   ├── listener/   アプリの起動・停止のときの処理
│   └── contents/   DBの接続情報の読み込み
├── src/main/webapp/
│   ├── WEB-INF/jsp/   画面（JSP）
│   └── css/           スタイルシート
├── src/test/java/     JUnit のテスト
├── db/                DBの初期化とマイグレーションのSQL
├── deploy/            サーバーに置くファイル（デプロイ・systemd・バックアップ・journald）
├── tools/             テストの実行と確認スクリプト
├── docker/            ローカル開発用の設定
└── .github/workflows/ CI/CD と死活監視
```

## 作者

Kurita Koichi（[KoichiKurita](https://github.com/KoichiKurita)）
