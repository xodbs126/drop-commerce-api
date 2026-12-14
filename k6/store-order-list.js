// F-45 판매자 주문 목록 (GET /stores/me/orders) 측정
// 앱은 perf 프로필로, 돌릴 때마다 새로 띄워서 잴 것. 주문 더미(dummy/order-dummy.sql)를 넣은 DB에서
// 조건은 QUERY로 고름 (기본 first)
// docker run --rm -i -e QUERY=deep grafana/k6:2.4.0 run - < k6/store-order-list.js
//
// 로그인: VU마다 처음 한 번만 (BCrypt 검사는 일부러 느린 연산이라, 매번 하면 로그인 시간을 재게 됨)
// 판매자: 기본은 VU마다 다른 판매점 (VU 1 → 4번, VU 2 → 5번, ...). STORE_ID를 주면 모든 VU가 그 판매점 하나
import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';

const BASE_URL = __ENV.BASE_URL || 'http://host.docker.internal:8080';
const PASSWORD = 'dummy-password';
// POST는 OriginInterceptor가 Origin 헤더를 app.allowed-origins와 비교함 (없으면 403 ORIGIN_NOT_ALLOWED)
const ORIGIN = __ENV.ORIGIN || 'http://localhost:3000';

// 판매점당 주문 약 1.16만 건 (주문 더미 559만 기준)
const QUERIES = {
    'first': () => '/stores/me/orders',                    // 첫 페이지 20건
    'deep': () => '/stores/me/orders?page=500',            // offset 10,000 (마지막 페이지는 약 580)
    'order-id': (orderId) => `/stores/me/orders?orderId=${orderId}`, // 주문 번호로 찾기, 1건
};

const QUERY = __ENV.QUERY || 'first';
const buildPath = QUERIES[QUERY];

if (!buildPath) {
    throw new Error(`QUERY는 ${Object.keys(QUERIES).join(', ')} 중 하나: ${QUERY}`);
}

// 드롭 더미에서 판매점 id를 100으로 나눈 나머지가 0~3인 20곳은 드롭이 전부 거절·취소라 주문이 0건 → 뺌
const STORES_WITH_ORDERS = [];
for (let id = 1; id <= 500; id++) {
    if (id % 100 >= 4) {
        STORES_WITH_ORDERS.push(id);
    }
}

function storeIdOf(vu) {
    if (__ENV.STORE_ID) {
        return Number(__ENV.STORE_ID);
    }
    return STORES_WITH_ORDERS[(vu - 1) % STORES_WITH_ORDERS.length];
}

export const options = {
    // 기본값은 반복마다 쿠키를 지움 → 세션 쿠키가 사라져 다시 로그인해야 함
    noCookiesReset: true,
    scenarios: {
        // 워밍업
        warmup: {
            executor: 'constant-vus',
            vus: 100,
            duration: '30s',
            gracefulStop: '5s',
        },
        // 본 측정
        measure: {
            executor: 'constant-vus',
            vus: 100,
            duration: '1m',
            startTime: '35s',
        },
    },
    // 로그인 요청은 빼고 목록 요청(type:list)만 판정
    // 목표는 명세서 4장 F-45 (12/15): p95 0.5초 미만, 에러율 1% 미만
    thresholds: {
        'http_req_duration{scenario:measure,type:list}': ['p(95)<500'],
        'http_req_failed{scenario:measure,type:list}': ['rate<0.01'],
        'http_reqs{scenario:measure,type:list}': ['count>0'],
        // 빈 목록을 재지 않게 (더미를 안 넣었거나 페이지가 범위를 넘으면 실패)
        'checks{scenario:measure,type:list}': ['rate==1'],
    },
    summaryTrendStats: ['avg', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
    const target = __ENV.STORE_ID ? `store ${__ENV.STORE_ID} only` : `${STORES_WITH_ORDERS.length} stores by VU`;
    console.log(`QUERY=${QUERY} ${BASE_URL}${buildPath('{orderId}')} (${target})`);
}

// VU마다 따로 가짐 (VU끼리 공유하지 않음)
let path = null;

function login() {
    const username = `dummy_owner_${String(storeIdOf(exec.vu.idInTest)).padStart(3, '0')}`;
    const res = http.post(`${BASE_URL}/login`, JSON.stringify({ username, password: PASSWORD }), {
        headers: { 'Content-Type': 'application/json', 'Origin': ORIGIN },
        tags: { type: 'login' },
    });
    if (res.status !== 204) {
        exec.test.abort(`login failed: ${username} → ${res.status}`);
    }

    // order-id: 내 판매점 주문 번호 하나를 첫 페이지 마지막 줄에서 가져옴
    let orderId = null;
    if (QUERY === 'order-id') {
        const first = http.get(`${BASE_URL}/stores/me/orders`, { tags: { type: 'login' } });
        const content = first.status === 200 ? first.json('content') : [];
        if (content.length === 0) {
            exec.test.abort(`no orders: ${username} → ${first.status}`);
        }
        orderId = content[content.length - 1].orderId;
    }
    path = buildPath(orderId);
}

export default function () {
    if (path === null) {
        login();
    }

    const res = http.get(`${BASE_URL}${path}`, { tags: { type: 'list' } });
    check(res, {
        'status is 200': (r) => r.status === 200,
        'content is not empty': (r) => r.status === 200 && r.json('content').length > 0,
    }, { type: 'list' });
}
