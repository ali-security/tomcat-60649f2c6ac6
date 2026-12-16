/*
 *  Licensed to the Apache Software Foundation (ASF) under one or more
 *  contributor license agreements.  See the NOTICE file distributed with
 *  this work for additional information regarding copyright ownership.
 *  The ASF licenses this file to You under the Apache License, Version 2.0
 *  (the "License"); you may not use this file except in compliance with
 *  the License.  You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.apache.coyote.http2;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameter;

import org.apache.tomcat.util.http.parser.HttpParser;


/**
 * Unit tests for Section 8.2 of <a href="https://tools.ietf.org/html/rfc7540">RFC 7540</a>.
 * <p>
 * The character ranges are split across concrete test classes so they can run in parallel.
 */
@RunWith(Parameterized.class)
public abstract class Http2Section_8_2BaseTest extends Http2TestBase {

    /*
     * One code point per equivalence class (control, HTAB, LF, CR, SP, first
     * VCHAR, separator, ':', upper case, last VCHAR, DEL, obs-text). Every test
     * opens a new HTTP/2 connection so sweeping all 256 characters here is too
     * slow. The full 0-255 range is covered by the HttpParser, HPACK literal
     * and HPACK Huffman unit tests.
     */
    private static final char[] CODE_POINTS = { 0x00, 0x09, 0x0A, 0x0D, 0x20, 0x21, 0x2C, 0x3A, 0x41, 0x7E,
            0x7F, 0x80, 0xE9, 0xFF };

    protected static Collection<Object[]> parameters(int startInclusive, int endExclusive) {
        Object[][] baseData = data();

        List<Object[]> parameterSets = new ArrayList<>();
        for (Object[] base : baseData) {
            if (startInclusive == 0) {
                parameterSets.add(new Object[] { "x-test", "x-value", Boolean.TRUE });
            }
            // Strings longer than 5 characters will be huffman encoded
            for (char c : CODE_POINTS) {
                if (c < startInclusive || c >= endExclusive) {
                    continue;
                }
                // HTTP/2 field names must be tokens and must be lower case
                boolean valid = HttpParser.isToken(c) && !Character.isUpperCase(c);
                // Non-Huffman field names
                parameterSets.add(new Object[] { "x-" + c + "t", "x-value", Boolean.valueOf(valid) });
                parameterSets.add(new Object[] { c + "x-t", "x-value", Boolean.valueOf(valid) });
                parameterSets.add(new Object[] { "x-t" + c, "x-value", Boolean.valueOf(valid) });
                // Huffman field names
                parameterSets
                        .add(new Object[] { "x-te" + c + "st", "x-value", Boolean.valueOf(valid) });
                parameterSets.add(new Object[] { c + "x-test", "x-value", Boolean.valueOf(valid) });
                parameterSets.add(new Object[] { "x-test" + c, "x-value", Boolean.valueOf(valid) });

                // HTTP/2 field values have same criteria as HTTP/1.1
                // Non-Huffman field values
                parameterSets.add(new Object[] { "x-test", "x-" + c + "v",
                        Boolean.valueOf(HttpParser.isFieldContent(c)) });
                parameterSets.add(new Object[] { "x-test", c + "x-v",
                        Boolean.valueOf(HttpParser.isFieldVChar(c)) });
                parameterSets.add(new Object[] { "x-test", "x-v" + c,
                        Boolean.valueOf(HttpParser.isFieldVChar(c)) });
                parameterSets.add(new Object[] { "x-test", "" + c,
                        Boolean.valueOf(HttpParser.isFieldVChar(c)) });
                // Huffman field values
                parameterSets.add(new Object[] { "x-test", "x-va" + c + "lue",
                        Boolean.valueOf(HttpParser.isFieldContent(c)) });
                parameterSets.add(new Object[] { "x-test", c + "x-value",
                        Boolean.valueOf(HttpParser.isFieldVChar(c)) });
                parameterSets.add(new Object[] { "x-test", "x-value" + c,
                        Boolean.valueOf(HttpParser.isFieldVChar(c)) });
            }
        }
        return parameterSets;
    }


    @Parameter(0)
    public String fieldName;

    @Parameter(1)
    public String fieldValue;

    @Parameter(2)
    public boolean valid;


    @Test
    public void testFieldNameAndValue() throws Exception {
        http2Connect();

        List<Header> headers = new ArrayList<>(4);
        headers.add(new Header(":method", "GET"));
        headers.add(new Header(":scheme", "http"));
        headers.add(new Header(":path", "/simple"));
        headers.add(new Header(":authority", "localhost:" + getPort()));
        headers.add(new Header(fieldName, fieldValue));

        byte[] headersFrameHeader = new byte[9];
        ByteBuffer headersPayload = ByteBuffer.allocate(128);

        buildGetRequest(headersFrameHeader, headersPayload, null, headers, 3);

        writeFrame(headersFrameHeader, headersPayload);

        parser.readFrame(true);

        String trace = output.getTrace();
        if (valid) {
            Assert.assertTrue(trace, trace.contains("3-Header-[:status]-[200]"));
        } else {
            Assert.assertTrue(trace, trace.contains("3-RST-[1]"));
        }
    }
}
