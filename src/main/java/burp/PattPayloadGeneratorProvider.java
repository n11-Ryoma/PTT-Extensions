package burp;

import burp.api.montoya.MontoyaApi;
import burp.api.montoya.core.ByteArray;
import burp.api.montoya.intruder.AttackConfiguration;
import burp.api.montoya.intruder.GeneratedPayload;
import burp.api.montoya.intruder.IntruderInsertionPoint;
import burp.api.montoya.intruder.PayloadGenerator;
import burp.api.montoya.intruder.PayloadGeneratorProvider;

import java.nio.charset.StandardCharsets;
import java.util.List;

public class PattPayloadGeneratorProvider implements PayloadGeneratorProvider {

    private final PayloadPanel panel;
    private final MontoyaApi api;

    public PattPayloadGeneratorProvider(PayloadPanel panel, MontoyaApi api) {
        this.panel = panel;
        this.api = api;
    }

    @Override
    public String displayName() {
        return "PATT Payload Browser";
    }

    @Override
    public PayloadGenerator providePayloadGenerator(AttackConfiguration attackConfiguration) {
        List<String> payloads = panel.getIntruderPayloads();
        if (payloads.isEmpty()) {
            api.logging().logToOutput(
                "[PATT] Intruder: no payload list set. " +
                "Open the PATT tab, select a category/file, then click 'Set for Intruder'."
            );
        } else {
            api.logging().logToOutput(
                "[PATT] Intruder attack started — " + payloads.size() + " payloads from: " + panel.getIntruderLabel()
            );
        }
        return new Generator(payloads);
    }

    private static class Generator implements PayloadGenerator {
        private final List<String> payloads;
        private int index = 0;

        Generator(List<String> payloads) {
            this.payloads = payloads;
        }

        @Override
        public GeneratedPayload generatePayloadFor(IntruderInsertionPoint insertionPoint) {
            if (index >= payloads.size()) {
                return GeneratedPayload.end();
            }
            byte[] bytes = payloads.get(index++).getBytes(StandardCharsets.UTF_8);
            return GeneratedPayload.payload(ByteArray.byteArray(bytes));
        }
    }
}
