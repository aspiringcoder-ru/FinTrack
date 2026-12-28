package com.example.data.sheets

object GoogleSheetsBackupScript {
    val code: String = """
function doPost(e) {
  try {
    var payload = JSON.parse(e.postData.contents);
    var ss = SpreadsheetApp.getActiveSpreadsheet();
    writeBackupSheet_(ss, 'Операции', ['Дата', 'Тип', 'Сумма', 'Категория', 'Комментарий', 'Источник', 'SyncID', 'Обновлено'], payload.transactions.map(function(t) {
      return [t.date, t.type, t.amount, t.categoryName, t.note, t.source, t.syncId, t.updatedAtMs];
    }));
    writeBackupSheet_(ss, 'Категории', ['Название', 'Тип', 'Иконка', 'Цвет', 'Лимит'], payload.categories.map(function(c) {
      return [c.name, c.type, c.iconKey, c.colorHex, c.monthlyBudget];
    }));
    return ContentService
      .createTextOutput(JSON.stringify({ok: true, transactions: payload.transactions.length, categories: payload.categories.length}))
      .setMimeType(ContentService.MimeType.JSON);
  } catch (err) {
    return ContentService
      .createTextOutput(JSON.stringify({ok: false, error: String(err)}))
      .setMimeType(ContentService.MimeType.JSON);
  }
}

function writeBackupSheet_(ss, name, header, rows) {
  var sheet = ss.getSheetByName(name) || ss.insertSheet(name);
  sheet.clear();
  sheet.getRange(1, 1, 1, header.length).setValues([header]);
  if (rows.length) {
    sheet.getRange(2, 1, rows.length, header.length).setValues(rows);
  }
}
""".trimIndent()
}
