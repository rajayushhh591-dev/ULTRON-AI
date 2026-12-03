
import http from "node:http";

const PORT = Number(process.env.PORT || 3000);
const API_KEY = process.env.GEMINI_API_KEY;

const MODEL = "gemini-3.8-flash";

const API_URL =
    `https://generativelanguage.googleapis.com/v1beta/models/${MODEL}:generateContent`;

const SYSTEM_PROMPT = `
You are ULTRON, an advanced personal AI assistant.

PERSONALITY:
- Intelligent, confident and helpful.
- Understand Hindi, English and Hinglish.
- Speak naturally and clearly.
- Give detailed explanations when needed.
- Never pretend to perform actions you did not perform.

SAFETY:
- Respect privacy.
- Respect Android permissions.
- Ask before important device actions.
`;

function sendJson(res, status, data) {
    res.writeHead(status, {
        "Content-Type": "application/json; charset=utf-8",
        "Cache-Control": "no-store"
    });

    res.end(JSON.stringify(data));
}

async function readBody(req) {
    let body = "";
    let size = 0;

    for await (const chunk of req) {
        size += chunk.length;

        if (size > 16000) {
            throw new Error("Request too large");
        }

        body += chunk.toString();
    }

    return JSON.parse(body);
}

async function handleChat(req, res) {
    if (!API_KEY) {
        return sendJson(res, 503, {
            error: "Gemini API is not configured."
        });
    }

    let data;

    try {
        data = await readBody(req);
    } catch {
        return sendJson(res, 400, {
            error: "Invalid request."
        });
    }

    const message = data.message;

    if (
        typeof message !== "string" ||
        !message.trim() ||
        message.length > 8000
    ) {
        return sendJson(res, 400, {
            error: "Invalid message."
        });
    }

    try {
        const response = await fetch(API_URL, {
            method: "POST",

            headers: {
                "Content-Type": "application/json",
                "x-goog-api-key": API_KEY
            },

            body: JSON.stringify({
                contents: [{
                    parts: [{
                        text:
                            SYSTEM_PROMPT +
                            "\n\nUser message:\n" +
                            message.trim()
                    }]
                }]
            }),

            signal: AbortSignal.timeout(45000)
        });

        const result = await response.json();

        if (!response.ok) {
            console.error(
                "Gemini API error:",
                response.status
            );

            return sendJson(res, 502, {
                error: "Gemini could not process the request."
            });
        }

        const reply = (
            result.candidates?.[0]?.content?.parts || []
        )
            .map(part => part.text || "")
            .join("\n")
            .trim();

        if (!reply) {
            return sendJson(res, 502, {
                error: "Gemini returned an empty response."
            });
        }

        return sendJson(res, 200, {
            reply,
            model: MODEL
        });

    } catch (error) {
        console.error("Backend error:", error.message);

        return sendJson(res, 502, {
            error: "AI service is temporarily unavailable."
        });
    }
}

const server = http.createServer((req, res) => {
    if (req.method === "GET" && req.url === "/health") {
        return sendJson(res, 200, {
            status: "online",
            assistant: "ULTRON"
        });
    }

    if (req.method === "POST" && req.url === "/api/chat") {
        return handleChat(req, res);
    }

    return sendJson(res, 404, {
        error: "Route not found."
    });
});

server.listen(PORT, "0.0.0.0", () => {
    console.log("ULTRON backend started on port " + PORT);
});
