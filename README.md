<div align="center">
  <br />
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/logo-white.svg" />
    <img src=".github/logo.svg" alt="rucQ" width="380" />
  </picture>
  <br />
  <br />
  <p>traP の合宿支援サービス <strong>rucQ</strong> の Android クライアントです。</p>
</div>

---

## ビルド方法

### 必要なもの

- Android Studio（Android SDK 37 以降）
- JDK 17 以降（Android Studio 同梱の JBR で可）

### 手順

1. Android Studio でこのディレクトリを開きます。
2. `app` 構成を選んでビルド・実行します。

コマンドラインからビルドする場合は次のとおりです。

```bash
./gradlew assembleDebug
```

> [!NOTE]
> `debug` ビルドの接続先は `http://localhost:3002`、`release` ビルドの接続先は `https://rucq.trap.jp` です。
> エミュレータや実機から手元の rucQ に接続するときは `adb reverse tcp:3002 tcp:<rucQ の Caddy のポート>` でホストに向けます。

## テスト

```bash
./gradlew testDebugUnitTest
./gradlew connectedDebugAndroidTest
```

`connectedDebugAndroidTest` はシードデータ入りのローカル rucQ に接続して動きます。端末の言語は英語にしておきます。
