<div align="center">

# PixGo

[简体中文](./README.md) | [English](./README.en.md) | **日本語**

**カメラからスマホへの取り込みアシスタント**

USB 有線取り込み · FTP 無線受信 · 閲覧と選択 · キュー転送 · 履歴確認

[GitHub](https://github.com/guliacer/PixGo) · [主な特長](#-主な特長) · [機能一覧](#-機能一覧) · [クイックスタート](#-クイックスタート) · [よくある質問](#-よくある質問)

[![Android](https://img.shields.io/badge/Android-10%2B-green.svg)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.1.20-blue.svg)](https://kotlinlang.org)
[![License](https://img.shields.io/badge/License-Apache%202.0-orange.svg)](LICENSE)

<br/>

<img src="./photo/01-home.webp" alt="PixGo ホーム" width="360" />

<p><sub>
<strong>ホームのイメージ：</strong>USB 接続、FTP 受信、転送済み写真、接続のヒントを一画面にまとめています。
設定・権限・About は上部入口から開き、取り込みの主フローをなるべく中断しません。
</sub></p>

</div>

> 💚 **PixGo はオープンソースです。安心してご利用ください。**  
> [Apache License 2.0](LICENSE) の下で公開しています。APK は [GitHub Releases](https://github.com/guliacer/PixGo/releases) から入手してください。  
> 不明な有料インストーラには支払わず、公式リポジトリで確認してください。

---

## ✨ 主な特長

> **PixGo** は接続・閲覧・受信・転送・履歴を一つのワークフローにまとめ、カメラ素材を素早くスマホへ落とします。

- 🔌 **2 つの取り込み経路** — USB 有線の閲覧取り込み、または FTP 無線プッシュ。用途で選択
- 🗂️ **ローカル優先** — ファイルは必ず設定した保存フォルダへ。「システムアルバムへ自動同期」は任意で独立
- ⚡ **再開できる転送** — バッチキュー、中断再開、取り込み済みの増分スキップ
- 🖼️ **あとから見返せる** — グリッド履歴、詳細プレビュー、評価・情報などの軽い整理

---

## 🚀 機能一覧

日常の使い順に並んでいます。各モジュールは能力説明のあと、スクリーンショットを置いています。

### 🏠 ホームと案内

- **一画面の入口** — USB 接続、FTP 受信、転送済み写真
- **接続ヒント** — ケーブル許可と同一ネットワークの FTP 設定
- **権限ガイド** — メディア、通知、USB を必要時に要求

<img src="./photo/01-home.webp" alt="ホーム" width="360" />

<img src="./photo/02-permissions.webp" alt="権限ガイド" width="360" />

---

### 🔌 USB 取り込み

- **3 ステップ** — カメラ接続 → ファイル選択 → 取り込み開始
- **対応機器** — MTP / Mass Storage。Sony / Canon / Nikon / DJI など一般的な機種
- **グリッド複数選択** — 写真・RAW・動画をまとめて選択
- **リアルタイム進捗** — 速度、キュー、一時停止 / 戻る

#### USB ガイド

カメラ接続後、スマホ側でファイルを選んで取り込みます。ファイルは設定フォルダに保存し、必要ならシステムアルバムへも同期できます。

<img src="./photo/03-usb-guide.webp" alt="USB ガイド" width="360" />

#### 閲覧と選択

ファイルブラウザで取り込み対象にチェックを入れ、一括ダウンロードできます。

<img src="./photo/07-browser-select.webp" alt="閲覧と選択" width="360" />

#### 転送中

キューが現在のバッチを処理し、対象ファイル・速度・空き容量を表示します。

<img src="./photo/08-transfer.webp" alt="転送中" width="360" />

---

### 📡 FTP 受信

- **スマホが受信端** — IP・ポート・ユーザー名・パスワードを表示
- **カメラから送信** — 同一ネットワーク設定後、写真をスマホへプッシュ
- **受信ログ** — 稼働中に受信数と本日の一覧を確認

#### FTP ガイド

カメラとスマホを同じネットワークにし、PixGo が表示するパラメータをカメラへ入力します。

<img src="./photo/04-ftp-guide.webp" alt="FTP ガイド" width="360" />

#### FTP 受信画面

**画面に表示中の値**でカメラを設定してください。パスワードは Android Keystore で保護されます。

<img src="./photo/11-ftp-receive.webp" alt="FTP 受信" width="360" />

信頼できるローカルネットワークでのみご利用ください。

---

### 🖼️ 転送履歴とプレビュー

- **タイムライン / グリッド** — 日単位で取り込みを振り返る
- **詳細プレビュー** — 回転、評価、情報、削除など軽い操作
- **ローカルパス** — 履歴は実ファイルを指す

<img src="./photo/09-history.webp" alt="転送履歴" width="360" />

<img src="./photo/10-viewer.webp" alt="写真プレビュー" width="360" />

<img src="./photo/12-viewer-detail.webp" alt="写真詳細" width="360" />

---

### ⚙️ 設定と About

- **接続方式** — ホームに USB / FTP 入口を出すか
- **転送の挙動** — 自動接続、増分取り込み、アルバム同期、保存フォルダ
- **プレビューと端末** — 画面常時点灯などの実行オプション
- **About** — バージョンとプロジェクト説明

#### 設定画面

保存フォルダが主の保存先です。「アルバムへ自動同期」はシステムアルバムへの公開だけを担い、両者は独立しています。

<img src="./photo/05-settings.webp" alt="設定" width="360" />

#### PixGo について

実際のバージョンは `app/build.gradle.kts` の `versionName` が正です（現在 **1.0.1**）。

<img src="./photo/06-about.webp" alt="About" width="360" />

---

## 🧾 更新履歴

技術詳細は [CHANGELOG.md](CHANGELOG.md)。ここではユーザー向けの要点のみ。

### V1.0.1（2026-08-10）

- 「アルバムへ自動同期」オフ時に FTP ファイルが専用領域へ落ちて見つからない問題を修正
- 転送履歴の「クリア」後に保存フォルダ走査で項目が復活する問題を修正
- 履歴から連続でホームへ戻ると白画面になる問題を修正
- MediaStore パス正規化により完了済み FTP 写真が履歴に出ない問題を修正
- ローカル / 履歴の大画像ビューに「共有」を追加

### V1.0.0（2026-07-27）

- 初回正式版：USB 取り込み、FTP 受信、転送履歴、設定とセキュリティ基線
- Sony / DJI サムネイルと転送性能、バックアップと整合性の強化

---

## 📥 クイックスタート

### 動作環境

| 項目 | 要件 |
|------|------|
| OS | Android 10+（API 29）、13+ 推奨 |
| 端末 | USB OTG 対応のスマホ / タブレット |
| 容量 | 空き 100MB 以上を推奨 |
| ネットワーク | FTP 受信時のみ必要。USB 取り込みはオフライン可 |

### インストール

1. **ダウンロード** [GitHub Releases](https://github.com/guliacer/PixGo/releases) から最新の `PixGo-vX.X.X.apk`（任意で `checksums.txt`）
2. **インストール** 提供元不明のアプリを許可してから導入
3. **権限付与** メディア・通知など必要な権限を案内どおりに許可  
   （[ホームと案内](#-ホームと案内) を参照）
4. **取り込み開始**
   - USB：カメラ接続 → 閲覧選択 → 選択をダウンロード  
     （[USB 取り込み](#-usb-取り込み) を参照）
   - FTP：受信開始 → 画面のパラメータをカメラへ入力 → 写真を送信  
     （[FTP 受信](#-ftp-受信) を参照）

### USB 操作の要約

1. データ / OTG ケーブルでカメラを接続。カメラは **PC Remote / MTP / PTP**（充電のみは不可）
2. スマホの USB 許可ダイアログで許可
3. PixGo でカメラを開き → ファイル選択 → 転送

### FTP 操作の要約

1. アプリ内の **FTP 受信** を開いて開始
2. **画面に表示中の IP・ポート・ユーザー名・パスワード** でカメラを設定  
   （パスワードは Keystore 保護。古い資料の固定弱いパスワードは使わない）
3. カメラとスマホが同一ネットワークになったら写真を送信

---

## ❓ よくある質問

<details>
<summary><b>ファイルはどこに保存されますか？「アルバムへ自動同期」との違いは？</b></summary>

**A：** 転送完了後、ファイルは常に設定の **保存フォルダ** に入ります。  
「アルバムへ自動同期」は任意の追加処理で、有効時のみシステムアルバム（MediaStore / DCIM など）へ公開します。  
両者は独立です。アルバム同期をオフにしても、ファイルは保存フォルダに残り、転送履歴にも表示されます。

</details>

<details>
<summary><b>FTP のパスワードは何ですか？古い資料の固定パスワードは使えますか？</b></summary>

**A：** FTP 受信画面に **現在表示されている** 認証情報を使ってください。カスタムパスワードは Android Keystore で保存されます。  
古いドキュメントや転載にある固定の弱いパスワードは使わないでください。

</details>

<details>
<summary><b>USB は繋がっているのにカメラが見つかりません</b></summary>

**A：** 次を確認してください。
1. スマホが OTG 対応で、USB アクセスを許可済み
2. カメラの USB モードが「充電のみ」ではない
3. ケーブルがデータ転送可能（充電専用線は不可）
4. PixGo ホームで USB 接続を押し、再スキャン

</details>

<details>
<summary><b>FTP の送信に失敗します</b></summary>

**A：** まずカメラとスマホが同じ LAN または同じテザリングかを確認します。  
次に画面の IP / ポート / ユーザー名 / パスワードがカメラ設定と完全一致しているか確認します。  
信頼できるローカルネットワークでのみ利用してください。

</details>

<details>
<summary><b>転送履歴に写真が出ません</b></summary>

**A：** 履歴は完了タスクに対応するローカルファイルを読みます。  
保存フォルダが書き込み可能か確認し、転送完了後に履歴を開いてください。  
保存フォルダを変更した直後は、新規転送は新パスへ。旧記録は旧パスを指したままです。

</details>

<details>
<summary><b>対応カメラは？</b></summary>

**A：** USB は一般的な MTP / Mass Storage（Sony / Canon / Nikon / DJI など）を対象にしています。  
FTP は、カメラがスマホ側 FTP サーバへプッシュできるかに依存します。実機確認を推奨します。

</details>

---

## 🏗️ アーキテクチャと技術スタック

Clean Architecture + MVVM · Jetpack Compose · Hilt · Coroutines · Room

| 区分 | 技術 | バージョン |
|------|------|------------|
| 言語 | Kotlin | 2.1.20 |
| UI | Compose BOM | 2025.05.01 |
| DI | Hilt | 2.55 |
| DB | Room | 2.7.0 |
| USB | libaums | 0.10.0 |
| FTP | Apache FTP Server | 1.2.0 |
| SDK | compile/target 36 · min 29 | |

依存カタログ：[gradle/libs.versions.toml](gradle/libs.versions.toml)

バージョンの唯一の正：`app/build.gradle.kts`

---

## 🔒 セキュリティ

- FTP パラメータはアプリ内表示を正とする。カスタムパスワードは Keystore 保存
- 脆弱性は公開 Issue ではなく [Security Advisories](https://github.com/guliacer/PixGo/security/advisories) へ非公開報告

---

## 🙏 謝辞

公益・開発支援：l0veyou、Joverna、君の公益、Any Router、辛佬/Nexus Studio、DC コミュニティ、Sharedchat  

オープンソース：libaums、Apache FTP Server、Jetpack Compose。テーマ参考 komi-store

---

## 📄 ライセンスと連絡先

[Apache License 2.0](LICENSE)

- Issues / Discussions: [github.com/guliacer/PixGo](https://github.com/guliacer/PixGo)
- Email: guliacer556@gmail.com
- WeChat: 1504481883（緊急）

最終更新: 2026-08-10
