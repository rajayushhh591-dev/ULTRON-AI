
import http from "node:http";

const PORT = Number(process.env.PORT || 3000);
const GEMINI_API_KEY = process.env.GEMINI_API_KEY;

const MODEL = "gemini-3.8-flash";
const GEMINI_URL =
    "https://generativelanguage.googleapis.com/v1beta/interactions";

const SYSTEM_PROMPT = `
You are ULTRON, an advanced personal AI assistant.

PERSONALITY:
- Intelligent, confident and helpful.
- Understand Hindi, English and Hinglish.
- Speak naturally and clearly.
- Give detailed answers when necessary.
- Never claim an action was completed unless it actually was.

SAFETY:
- Respect user privacy.
- Never bypass Android permissions.
- Ask for confirmation before important device actions.
- Never pretend to control the device when no tool is connected.
`;

const requestCounts = new Map();
const WINDOW_MS = 60_000;
const MAX_REQUESTS = 20;
const MAX_BODY_SIZE = 16_000;

function sendJson(res, status, data) {
    res.writeHead(status, {
        "Content-Type": "application/json; charset=utf-8",
        "Cache-Control": "no-store"
    });

    res.end(JSON.stringify(data));
}

function isRateLimited(ip) {
    const now = Date.now();
    const record = requestCounts.get(ip);

    if (!record || now - record.start > WINDOW_MS) {
        requestCounts.set(ip, {
            start: now,
            count: 1
        });

        return false;
    }

    record.count++;

    return record.count > MAX_REQUESTS;
}

function readBody(req) {
    return new Promise((resolve, reject) => {
        let body = "";
        let size = 0;

        req.on("data", chunk => {
            size += chunk.length;

            if (size > MAX_BODY_SIZE) {
                reject(new Error("Request too large"));
                req.destroy();
                return;
            }

            body += chunk.toString();
        });

        req.on("end", () => resolve(body));
        req.on("error", reject);
    });
}

async function handleChat(req, res) {
    if (!GEMINI_API_KEY) {
        return sendJson(res, 503, {
            error: "AI service is not configured."
        });
    }

    const ip = req.socket.remoteAddress || "unknown";

    if (isRateLimited(ip)) {
        return sendJson(res, 429, {
            error: "Too many requests. Please wait."
        });
    }

    let requestData;

    try {
        const body = await readBody(req);
        requestData = JSON.parse(body);
    } catch {
        return sendJson(res, 400, {
            error: "Invalid request body."
        });
    }

    const message = requestData.message;

    if (
        typeof message !== "string" ||
        message.trim().length === 0 ||
        message.length > 8000
    ) {
        return sendJson(res, 400, {
            error: "Message must contain 1 to 8000 characters."
        });
    }

    try {
        const response = await fetch(GEMINI_URL, {
            method: "POST",

            headers: {
                "Content-Type": "application/json",
                "x-goog-api-key": GEMINI_API_KEY
            },

            body: JSON.stringify({
                model: MODEL,
                store: false,

                input: [
                    {
                        type: "user_input",
                        content:
                            SYSTEM_PROMPT +
                            "\n\nUser message:\n" +
                            message.trim()
                    }
                ]
            }),

            signal: AbortSignal.timeout(45000)
        });

        const data = await response.json();

        if (!response.ok) {
            console.error(
                "Gemini request failed:",
                response.status
            );

            return sendJson(res, 502, {
                error: "Gemini service could not process the request."
            });
        }

        const reply = (data.steps || [])
            .filter(step => step.type === "model_output")
            .flatMap(step => step.content || [])
            .filter(part => part.type === "text")
            .map(part => part.text)
            .join("\n")
            .trim();

        if (!reply) {
            return sendJson(res, 502, {
                error: "Gemini returned no text response."
            });
        }

        return sendJson(res, 200, {
            reply,
            model: MODEL
        });

    } catch (error) {
        console.error("AI request error:", error.message);

        return sendJson(res, 502, {
            error: "AI service is temporarily unavailable."
        });
    }
}

const server = http.createServer(async (req, res) => {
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
    console.log(`ULTRON backend listening on port ${PORT}`);
});
