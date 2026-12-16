import com.android.aapt.Resources.ResourceTable;
import com.google.protobuf.Descriptors.FieldDescriptor;
import com.google.protobuf.Message;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Removes source locations and compiler-only resource comments from an unsigned App Bundle.
 * Resource values and runtime identifiers stay intact.
 */
class NormalizeBundle {
    private static Message withoutSourceLocations(Message message) {
        Message.Builder updated = message.toBuilder();
        for (Map.Entry<FieldDescriptor, Object> entry : message.getAllFields().entrySet()) {
            FieldDescriptor field = entry.getKey();
            if (field.getName().equals("comment") || (field.getName().equals("source_pool") && message instanceof ResourceTable)) {
                updated.clearField(field);
            } else if (field.getJavaType() == FieldDescriptor.JavaType.MESSAGE) {
                if (field.getMessageType().getFullName().equals("aapt.pb.Source")) {
                    updated.clearField(field);
                } else if (field.isRepeated()) {
                    List<?> nested = (List<?>) entry.getValue();
                    for (int index = 0; index < nested.size(); index++) {
                        updated.setRepeatedField(field, index, withoutSourceLocations((Message) nested.get(index)));
                    }
                } else {
                    updated.setField(field, withoutSourceLocations((Message) entry.getValue()));
                }
            }
        }
        return updated.build();
    }

    public static void main(String[] args) throws IOException {
        if (args.length != 2) {
            throw new IllegalArgumentException("Expected input and output bundle paths");
        }
        try (ZipFile original = new ZipFile(args[0]);
             var target = new ZipOutputStream(Files.newOutputStream(Path.of(args[1])))) {
            for (ZipEntry entry : original.stream().sorted(Comparator.comparing(ZipEntry::getName)).toList()) {
                if (entry.getName().startsWith("META-INF/") && entry.getName().endsWith(".SF")) {
                    throw new IOException("Expected an unsigned App Bundle");
                }
                ZipEntry outputEntry = new ZipEntry(entry.getName());
                outputEntry.setTimeLocal(LocalDateTime.of(1980, 1, 1, 0, 0));
                target.putNextEntry(outputEntry);
                try (var input = original.getInputStream(entry)) {
                    if (entry.getName().endsWith("/resources.pb")) {
                        withoutSourceLocations(ResourceTable.parseFrom(input)).writeTo(target);
                    } else {
                        input.transferTo(target);
                    }
                }
                target.closeEntry();
            }
        }
    }
}
