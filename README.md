# Tag Tracker 日本語版

Google Find Hub 対応タグの検出位置と移動履歴を地図で確認できる Android・Web アプリです。日本語化とアプリ内更新に対応した非公式フォークです。

[日本語版の最新 APK](https://github.com/neco222/tag-tracker.JP/releases/latest) ・ [使い方と注意事項](README.ja.md) ・ [翻訳済みソース](https://github.com/neco222/tag-tracker.JP/tree/ja) ・ [自動ビルド](https://github.com/neco222/tag-tracker.JP/actions/workflows/japanese-apk.yml)

日本語版はすべての機能を無料で使えます。複数のタグを切り替え、保存済みの移動履歴を期間指定で表示・再生できます。CSV・GPX への書き出しやガードモードにも購入やキーの登録は不要です。

初回は Releases の **TagTracker-JP.apk** をインストールします。以降は更新通知またはアプリ内の「更新を確認」から上書き更新できます。本家とは別のアプリです。

Android 版では履歴を端末に保存します。Google ドライブへの同期は任意です。標準の自動同期は「直近 24 時間」が初期設定で、「設定 → 3. 保存と同期 → 同期する期間を選ぶ」で「全期間」に変更できます。自分でファイルを指定した場合は全期間を保存します。

Android 版に専用サーバーは不要です。位置情報の取得には Google と通信し、住所の表示にはタグの最終検出地点の緯度・経度を OpenStreetMap の Nominatim に送信します。[外部サービスとの通信](README.ja.md#外部サービスとの通信)もご確認ください。

管理用の main は本家の初期コードと日本語化ツールを含みます。配布版は **ja ブランチ** と各リリースタグを参照してください。管理者が自動署名を行うには、初回と同じ鍵を GitHub Actions のシークレット `JP_SIGNING_BUNDLE` に登録します。

[本家 Tag Tracker](https://github.com/Shekh-Muhsen/tag-tracker) と [GoogleFindMyTools](https://github.com/leonboe1/GoogleFindMyTools) に基づきます。[GPL-3.0](LICENSE) ・ [利用上の注意](LEGAL.md)
