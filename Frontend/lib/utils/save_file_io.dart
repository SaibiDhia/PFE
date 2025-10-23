import 'dart:io';
import 'dart:typed_data';
import 'package:path_provider/path_provider.dart';
import 'package:open_filex/open_filex.dart';

Future<void> saveBytes({
  required Uint8List bytes,
  required String suggestedFilename,
  required String mimeType,
}) async {
  final dir = await getTemporaryDirectory();
  // Si pas d’extension, essaie d’en déduire une simple d’après le mime
  var filename = suggestedFilename;
  if (!filename.contains('.')) {
    if (mimeType == 'application/pdf') {
      filename += '.pdf';
    } else if (mimeType.startsWith('image/')) {
      filename += '.${mimeType.split('/').last}';
    } else {
      filename += '.bin';
    }
  }

  final file = File('${dir.path}/$filename');
  await file.writeAsBytes(bytes);
  // Ouvre le fichier avec une app du téléphone
  await OpenFilex.open(file.path);
}
