import http from "k6/http";
import { check } from "k6";
import { BASE, json, login } from "./helpers.js";

// Times Generate for All, then reads the salary list
export const options = { vus: 1, iterations: 1 };

export default function () {
    const token = login("admin@load.test");

    const res = http.post(`${BASE}/bulk/salary/generate?month=11&year=2026`, null,
        { ...json(token), timeout: "15m", tags: { name: "bulk" } });
    check(res, { "bulk finished": (r) => r.status === 200 });
    console.log(`Generate for All took ${(res.timings.duration / 1000).toFixed(1)} s`);
    console.log(String(res.body).slice(0, 400));

    const view = http.get(`${BASE}/salary/view?scope=ALL`, json(token));
    check(view, { "salary list 200": (r) => r.status === 200 });
    console.log(`Salary list took ${view.timings.duration.toFixed(0)} ms`);
}