import http from "k6/http";

export const BASE = "http://localhost:8080/employee";
export const json = (token) => ({
    headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
});

export function login(email) {
    const res = http.post(`${BASE}/login`, JSON.stringify({ email, password: "Load@12345" }),
        { headers: { "Content-Type": "application/json" }, tags: { name: "login" } });
    if (res.status !== 200) throw new Error(`Login failed for ${email}: ${res.status} ${res.body}`);
    return res.json("token");
}

// 100 employee tokens, fetched once before the test
export function employeeTokens() {
    return Array.from({ length: 100 }, (_, i) => login(`emp${i + 1}@load.test`));
}