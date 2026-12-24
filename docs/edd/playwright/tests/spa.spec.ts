import { test, expect, type Page, type Route } from '@playwright/test';

const BASE_URL = 'http://127.0.0.1:4173';

const VEICULO_ATIVO_ID = '550e8400-e29b-41d4-a716-446655440000';
const VEICULO_INATIVO_ID = '550e8400-e29b-41d4-a716-446655440001';

const CONDUTOR_OK_ID = '22222222-2222-4222-8222-222222222201';
const CONDUTOR_VENCIDO_ID = '22222222-2222-4222-8222-222222222202';
const CONDUTOR_GESTAO_ID = '22222222-2222-4222-8222-222222222203';

const AUTOR_OK_ID = '11111111-1111-4111-8111-111111111101';
const AUTOR_GESTAO_ID = '11111111-1111-4111-8111-111111111103';

const EVENTO_SAIDA_ID = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const EVENTO_ABAST_ID = 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb';
const EVENTO_RETIFICACAO_ID = 'cccccccc-cccc-4ccc-8ccc-cccccccccccc';

type Papel = 'ROLE_SERVIDOR' | 'ROLE_GESTAO_FROTA';

interface MockJwtClaims {
  sub: string;
  autorId: string;
  condutorId: string;
  nome: string;
  email: string;
  papeis: Papel[];
  exp: number;
}

function makeMockJwt(claims: MockJwtClaims): string {
  const header = Buffer.from(JSON.stringify({ alg: 'HS256', typ: 'JWT' })).toString('base64url');
  const payload = Buffer.from(JSON.stringify(claims)).toString('base64url');
  const signature = Buffer.from('mock-hs256-signature').toString('base64url');
  return `${header}.${payload}.${signature}`;
}

interface CapturedRequest {
  method: string;
  pathname: string;
  headers: Record<string, string>;
  body: unknown;
}

async function setupApiMocks(page: Page) {
  const captured: CapturedRequest[] = [];
  let retificacaoAplicada = false;

  const baseEventos = [
    {
      eventoId: EVENTO_ABAST_ID,
      veiculoId: VEICULO_ATIVO_ID,
      placa: 'ABC-1D23',
      tipoEvento: 'ABASTECIMENTO',
      registradoEm: '2026-12-24T13:15:00Z',
      hodometro: 42180,
      divergenciaPendente: true,
      detalheAuditoria: 'Discrepância aritmética acima de R$ 0,05',
      litros: 40,
      precoPorLitro: 6.0,
      valorTotal: 245.0,
    },
    {
      eventoId: EVENTO_SAIDA_ID,
      veiculoId: VEICULO_ATIVO_ID,
      placa: 'ABC-1D23',
      tipoEvento: 'SAIDA',
      registradoEm: '2026-12-24T11:00:00Z',
      hodometro: 42100,
      divergenciaPendente: false,
      detalheAuditoria: null,
    },
  ];

  await page.route('**/api/v1/**', async (route: Route) => {
    const req = route.request();
    const url = new URL(req.url());
    const pathname = url.pathname;
    const method = req.method();
    const headers = req.headers();

    let parsedBody: unknown = null;
    if (req.postData()) {
      try {
        parsedBody = JSON.parse(req.postData()!);
      } catch {
        parsedBody = req.postData();
      }
    }

    captured.push({ method, pathname, headers, body: parsedBody });

    const json = (status: number, data: unknown, contentType = 'application/json') =>
      route.fulfill({
        status,
        contentType,
        body: JSON.stringify(data),
      });

    // Auth
    if (pathname === '/api/v1/auth/login' && method === 'POST') {
      const loginBody = parsedBody as { usuario?: string };
      const exp = Math.floor(Date.now() / 1000) + 900;

      if (loginBody.usuario === 'gestao.frota') {
        const papeis: Papel[] = ['ROLE_GESTAO_FROTA'];
        return json(200, {
          accessToken: makeMockJwt({
            sub: 'gestao.frota',
            autorId: AUTOR_GESTAO_ID,
            condutorId: CONDUTOR_GESTAO_ID,
            nome: 'Ana Gestora',
            email: 'gestao.frota@frota.local',
            papeis,
            exp,
          }),
          tokenType: 'Bearer',
          expiresInSeconds: 900,
          refreshToken: 'refresh-gestao-frota-token',
          papeis,
        });
      }

      const papeis: Papel[] = ['ROLE_SERVIDOR'];
      return json(200, {
        accessToken: makeMockJwt({
          sub: 'condutor.ok',
          autorId: AUTOR_OK_ID,
          condutorId: CONDUTOR_OK_ID,
          nome: 'Maria Silva',
          email: 'condutor.ok@frota.local',
          papeis,
          exp,
        }),
        tokenType: 'Bearer',
        expiresInSeconds: 900,
        refreshToken: 'refresh-condutor-ok-token',
        papeis,
      });
    }

    if (pathname === '/api/v1/auth/logout' && method === 'POST') {
      return route.fulfill({ status: 204, body: '' });
    }

    // Condutores públicos
    if (pathname === '/api/v1/condutores' && method === 'GET') {
      return json(200, [
        {
          condutorId: CONDUTOR_OK_ID,
          nome: 'Maria Silva',
          matriculaCorporativa: 'condutor.ok',
          habilitado: true,
        },
        {
          condutorId: CONDUTOR_VENCIDO_ID,
          nome: 'Roberto Lima',
          matriculaCorporativa: 'condutor.vencido',
          habilitado: true,
        },
      ]);
    }

    // Estado operacional dos veículos
    if (pathname === `/api/v1/veiculos/${VEICULO_ATIVO_ID}` && method === 'GET') {
      return json(
        200,
        {
          veiculoId: VEICULO_ATIVO_ID,
          placa: 'ABC-1D23',
          modelo: 'Fiat Strada 1.3',
          setor: 'Unidade Leste',
          status: 'ATIVO',
          viagemAberta: false,
          ultimoHodometroEfetivo: 42100,
          _links: {
            self: { href: `/api/v1/veiculos/${VEICULO_ATIVO_ID}`, method: 'GET' },
            'registrar-saida': { href: `/api/v1/veiculos/${VEICULO_ATIVO_ID}/saidas`, method: 'POST' },
            'registrar-abastecimento': {
              href: `/api/v1/veiculos/${VEICULO_ATIVO_ID}/abastecimentos`,
              method: 'POST',
            },
            'registrar-pedagio': {
              href: `/api/v1/veiculos/${VEICULO_ATIVO_ID}/pedagios`,
              method: 'POST',
            },
          },
        },
        'application/hal+json'
      );
    }

    if (pathname === `/api/v1/veiculos/${VEICULO_INATIVO_ID}` && method === 'GET') {
      return json(
        200,
        {
          veiculoId: VEICULO_INATIVO_ID,
          placa: 'XYZ-9K88',
          modelo: 'Renault Duster 1.6',
          setor: 'Garagem Central',
          status: 'INATIVO',
          viagemAberta: false,
          ultimoHodometroEfetivo: 87450,
          _links: {
            self: { href: `/api/v1/veiculos/${VEICULO_INATIVO_ID}`, method: 'GET' },
          },
        },
        'application/hal+json'
      );
    }

    // Abastecimento
    if (pathname === `/api/v1/veiculos/${VEICULO_ATIVO_ID}/abastecimentos` && method === 'POST') {
      return json(201, {
        eventoId: EVENTO_ABAST_ID,
        veiculoId: VEICULO_ATIVO_ID,
        registradoEm: '2026-12-24T13:15:00Z',
        divergenciaAritmeticaDetectada: true,
      });
    }

    // Saída (CNH expirada para condutor.vencido)
    if (pathname === `/api/v1/veiculos/${VEICULO_ATIVO_ID}/saidas` && method === 'POST') {
      const payload = parsedBody as { condutorHabilitadoId?: string };
      if (payload?.condutorHabilitadoId === CONDUTOR_VENCIDO_ID) {
        return json(
          422,
          {
            type: 'https://api.a-que-ponto-chegamos.local/errors/cnh-expirada',
            title: 'CNH expirada',
            status: 422,
            detail:
              'Não foi possível iniciar a saída porque a CNH do condutor está vencida. Acione o Setor de Gestão da Frota para atualização cadastral.',
            instance: pathname,
            errorCode: 'CNH_EXPIRADA',
          },
          'application/problem+json'
        );
      }

      return json(201, {
        eventoId: EVENTO_SAIDA_ID,
        veiculoId: VEICULO_ATIVO_ID,
        registradoEm: '2026-12-24T11:00:00Z',
        autoFechamentoAplicado: false,
        divergenciaHodometroDetectada: false,
      });
    }

    // Gestão: Veículos
    if (pathname === '/api/v1/gestao/veiculos' && method === 'GET') {
      return json(200, {
        content: [
          {
            veiculoId: VEICULO_ATIVO_ID,
            placa: 'ABC-1D23',
            modelo: 'Fiat Strada 1.3',
            setor: 'Unidade Leste',
            status: 'ATIVO',
            qrCodeUrl: `/v/${VEICULO_ATIVO_ID}`,
          },
          {
            veiculoId: VEICULO_INATIVO_ID,
            placa: 'XYZ-9K88',
            modelo: 'Renault Duster 1.6',
            setor: 'Garagem Central',
            status: 'INATIVO',
            qrCodeUrl: `/v/${VEICULO_INATIVO_ID}`,
          },
        ],
        meta: { page: 0, size: 100, totalElements: 2, totalPages: 1 },
      });
    }

    // Gestão: Condutores
    if (pathname === '/api/v1/gestao/condutores' && method === 'GET') {
      return json(200, {
        content: [
          {
            condutorId: CONDUTOR_OK_ID,
            nome: 'Maria Silva',
            matriculaCorporativa: 'condutor.ok',
            validadeCnh: '2028-10-15',
            habilitado: true,
          },
          {
            condutorId: CONDUTOR_VENCIDO_ID,
            nome: 'Roberto Lima',
            matriculaCorporativa: 'condutor.vencido',
            validadeCnh: '2026-11-15',
            habilitado: true,
          },
        ],
        meta: { page: 0, size: 100, totalElements: 2, totalPages: 1 },
      });
    }

    // Gestão: Auditoria
    if (pathname === '/api/v1/gestao/auditoria/eventos' && method === 'GET') {
      const content = retificacaoAplicada
        ? [
            {
              eventoId: EVENTO_RETIFICACAO_ID,
              veiculoId: VEICULO_ATIVO_ID,
              placa: 'ABC-1D23',
              tipoEvento: 'RETIFICACAO',
              registradoEm: '2026-12-24T13:30:00Z',
              hodometro: 42250,
              divergenciaPendente: false,
              eventoReferenciadoId: EVENTO_ABAST_ID,
              motivoRetificacao: 'Correção de hodômetro confirmada via cupom fiscal',
            },
            {
              ...baseEventos[0],
              divergenciaPendente: false,
              detalheAuditoria: null,
            },
            baseEventos[1],
          ]
        : baseEventos;

      return json(200, {
        content,
        meta: { page: 0, size: 20, totalElements: content.length, totalPages: 1 },
      });
    }

    // Gestão: Retificação
    if (
      pathname === `/api/v1/gestao/eventos/${EVENTO_ABAST_ID}/retificacoes` &&
      method === 'POST'
    ) {
      retificacaoAplicada = true;
      const body = parsedBody as { motivo?: string; novoHodometro?: number };
      return json(201, {
        eventoId: EVENTO_RETIFICACAO_ID,
        veiculoId: VEICULO_ATIVO_ID,
        placa: 'ABC-1D23',
        tipoEvento: 'RETIFICACAO',
        registradoEm: '2026-12-24T13:30:00Z',
        hodometro: body?.novoHodometro ?? 42250,
        divergenciaPendente: false,
        eventoReferenciadoId: EVENTO_ABAST_ID,
        motivoRetificacao: body?.motivo ?? '',
      });
    }

    // Gestão: Exportar CSV
    if (pathname === '/api/v1/gestao/auditoria/eventos/export' && method === 'GET') {
      const csv = [
        'evento_id,veiculo_id,placa,tipo_evento,registrado_em,hodometro,litros,preco_por_litro,valor_total,divergencia_pendente',
        `${EVENTO_ABAST_ID},${VEICULO_ATIVO_ID},ABC-1D23,ABASTECIMENTO,2026-12-24T13:15:00Z,42180,40.000,6.00,245.00,false`,
      ].join('\n');

      return route.fulfill({
        status: 200,
        headers: {
          'Content-Type': 'text/csv; charset=utf-8',
          'Content-Disposition': 'attachment; filename="auditoria-frota-2026-12.csv"',
        },
        body: csv,
      });
    }

    return json(404, {
      type: 'about:blank',
      title: 'Endpoint não mockado',
      status: 404,
      detail: `Mock não encontrado para ${method} ${pathname}`,
      errorCode: 'VALIDACAO_ENTRADA',
    });
  });

  return { captured };
}

async function assertNoHorizontalOverflow(page: Page) {
  const overflow = await page.evaluate(() => ({
    scrollWidth: document.documentElement.scrollWidth,
    innerWidth: window.innerWidth,
  }));
  expect(overflow.scrollWidth).toBeLessThanOrEqual(overflow.innerWidth);
}

async function assertMobileTouchTargets(page: Page) {
  const targets = page.locator(
    'button.btn:visible, a.btn:visible, input.field__input:visible, select.field__input:visible'
  );
  const count = await targets.count();
  expect(count).toBeGreaterThan(0);

  for (let i = 0; i < count; i += 1) {
    const box = await targets.nth(i).boundingBox();
    expect(box).not.toBeNull();
    expect(box!.height).toBeGreaterThanOrEqual(44);
    expect(box!.width).toBeGreaterThanOrEqual(44);
  }
}

test.describe('SPA Vue 3 E2E — Fluxos de Pátio (Mobile) e Gestão (Desktop)', () => {
  test('Mobile (390x844): login demo, leitura QR, abastecimento com alerta não-bloqueante, CNH_EXPIRADA e veículo INATIVO', async ({
    page,
    context,
  }) => {
    await context.grantPermissions(['geolocation']);
    await context.setGeolocation({ latitude: -23.5505, longitude: -46.6333 });
    await page.setViewportSize({ width: 390, height: 844 });

    const { captured } = await setupApiMocks(page);

    // 1. Redireciona para /login e realiza login 1-clique como condutor.ok
    await page.goto(`${BASE_URL}/`, { waitUntil: 'networkidle' });
    await expect(page).toHaveURL(/\/login/);

    await expect(page.getByTestId('demo-login-condutor.ok')).toBeVisible();
    await assertMobileTouchTargets(page);
    await page.getByTestId('demo-login-condutor.ok').click();

    // 2. Tela inicial "/" ("Simular leitura de QR Code") listando ABC-1D23 e XYZ-9K88
    await expect(page).toHaveURL(`${BASE_URL}/`);
    await expect(page.getByRole('heading', { name: 'Simular leitura de QR Code' })).toBeVisible();
    await expect(page.getByTestId('qr-card-ABC-1D23')).toContainText('Veículo Ativo');
    await expect(page.getByTestId('qr-card-XYZ-9K88')).toContainText('Inativo / Manutenção');
    await assertNoHorizontalOverflow(page);
    await assertMobileTouchTargets(page);

    // 3. Tocar em ABC-1D23 -> /veiculos/550e8400-e29b-41d4-a716-446655440000
    await page.getByTestId('btn-ler-qr-ABC-1D23').click();
    await expect(page).toHaveURL(`${BASE_URL}/veiculos/${VEICULO_ATIVO_ID}`);
    await expect(page.getByTestId('vehicle-plate')).toHaveText('ABC-1D23');

    // Ações dirigidas por _links HATEOAS
    await expect(page.getByTestId('tab-registrar-saida')).toBeVisible();
    await expect(page.getByTestId('tab-registrar-abastecimento')).toBeVisible();
    await expect(page.getByTestId('tab-registrar-pedagio')).toBeVisible();
    await expect(page.getByTestId('tab-registrar-chegada')).toHaveCount(0);
    await assertNoHorizontalOverflow(page);
    await assertMobileTouchTargets(page);

    // 4. Abastecimento: regressão de fronteira R$ 0,05 (10 * 6.01 = 60.10 vs 60.15/60.16) e fluxo completo
    await page.getByTestId('tab-registrar-abastecimento').click();
    await page.getByTestId('input-abast-hodometro').fill('42180');

    const warnBanner = page.getByTestId('alert-abastecimento-divergencia');

    // Fronteira exata: diff = R$ 0,05 não deve renderizar alerta
    await page.getByTestId('input-abast-litros').fill('10');
    await page.getByTestId('input-abast-preco').fill('6.01');
    await page.getByTestId('input-abast-total').fill('60.15');
    await expect(warnBanner).toHaveCount(0);

    // Fronteira +1 centavo: diff = R$ 0,06 deve renderizar alerta não-bloqueante
    await page.getByTestId('input-abast-total').fill('60.16');
    await expect(warnBanner).toBeVisible();
    await expect(warnBanner).toHaveClass(/alert--warn/);

    // Fluxo completo com divergência > R$ 0,05 -> modal + Idempotency-Key
    await page.getByTestId('input-abast-litros').fill('40,00');
    await page.getByTestId('input-abast-preco').fill('6,00');
    await page.getByTestId('input-abast-total').fill('245,00');
    await page.getByTestId('input-abast-posto').fill('Posto Central');

    await expect(warnBanner).toBeVisible();
    await expect(warnBanner).toHaveClass(/alert--warn/);
    await expect(page.getByTestId('btn-revisar-lancamento')).toBeEnabled();

    await page.getByTestId('btn-revisar-lancamento').click();

    const confirmModal = page.locator('.confirm-modal');
    await expect(confirmModal).toBeVisible();
    await expect(confirmModal.locator('.kv-row')).toHaveCount(9);
    await assertNoHorizontalOverflow(page);
    await assertMobileTouchTargets(page);

    await page.getByTestId('btn-confirmar-imutavel').click();
    await expect(page.getByTestId('lancamento-sucesso')).toBeVisible();

    const abastReq = captured.find(
      (r) =>
        r.method === 'POST' &&
        r.pathname === `/api/v1/veiculos/${VEICULO_ATIVO_ID}/abastecimentos`
    );
    expect(abastReq).toBeDefined();
    expect(abastReq!.headers['idempotency-key']).toBeTruthy();
    expect(abastReq!.headers['idempotency-key'].length).toBeGreaterThanOrEqual(8);

    // 5. Saída com condutor de CNH expirada -> problem+json CNH_EXPIRADA em alert--danger citando Setor de Gestão da Frota
    await page.getByTestId('tab-registrar-saida').click();
    await page.getByTestId('select-condutor').selectOption(CONDUTOR_VENCIDO_ID);
    await page.getByTestId('input-saida-hodometro').fill('42200');
    await page.getByTestId('input-saida-origem').fill('Garagem Central');
    await page.getByTestId('input-saida-destino').fill('Unidade Leste');

    await page.getByTestId('btn-revisar-lancamento').click();
    await expect(page.getByTestId('modal-confirmacao-imutavel')).toBeVisible();
    await page.getByTestId('btn-confirmar-imutavel').click();

    const problemAlert = page.getByTestId('submit-problem-alert');
    await expect(problemAlert).toBeVisible();
    await expect(problemAlert).toHaveClass(/alert--danger/);
    await expect(problemAlert).toContainText('CNH_EXPIRADA');
    await expect(problemAlert).toContainText('Setor de Gestão da Frota');

    // 6. Voltar e abrir veículo INATIVO XYZ-9K88 -> alert--danger fora de operação
    await page.getByTestId('btn-voltar-qr').click();
    await expect(page).toHaveURL(`${BASE_URL}/`);

    await page.getByTestId('btn-ler-qr-XYZ-9K88').click();
    await expect(page).toHaveURL(`${BASE_URL}/veiculos/${VEICULO_INATIVO_ID}`);

    const inativoAlert = page.getByTestId('alert-veiculo-inativo');
    await expect(inativoAlert).toBeVisible();
    await expect(inativoAlert).toHaveClass(/alert--danger/);
    await expect(inativoAlert).toContainText('Veículo fora de operação');
    await expect(page.getByTestId('patio-form-section')).toHaveCount(0);
    await assertNoHorizontalOverflow(page);
  });

  test('Desktop (1280x800): painel /gestao com tabela fixed, uuid-chip, retificação com Idempotency-Key e export CSV', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1280, height: 800 });

    const { captured } = await setupApiMocks(page);

    // 1. Login como gestao.frota e navegação para /gestao
    await page.goto(`${BASE_URL}/login`, { waitUntil: 'networkidle' });
    await page.getByTestId('demo-login-gestao.frota').click();

    await expect(page).toHaveURL(`${BASE_URL}/`);
    await page.getByTestId('link-gestao-frota').click();
    await expect(page).toHaveURL(`${BASE_URL}/gestao`);

    // 2. .audit-table com table-layout: fixed, zero overflow horizontal, .uuid-chip curto + title/data-full-uuid
    const auditTable = page.locator('.audit-table');
    await expect(auditTable).toBeVisible();
    await expect(page.getByTestId(`audit-row-${EVENTO_ABAST_ID}`)).toBeVisible();

    const tableLayout = await auditTable.evaluate(
      (el) => window.getComputedStyle(el).tableLayout
    );
    expect(tableLayout).toBe('fixed');

    await assertNoHorizontalOverflow(page);

    const uuidChips = page.locator('.uuid-chip');
    const chipCount = await uuidChips.count();
    expect(chipCount).toBeGreaterThanOrEqual(2);

    for (let i = 0; i < chipCount; i += 1) {
      const chip = uuidChips.nth(i);
      const text = (await chip.textContent())?.trim() ?? '';
      const title = await chip.getAttribute('title');
      const fullUuid = await chip.getAttribute('data-full-uuid');

      expect(text).toMatch(/^[0-9a-f]{8}\.\.\.$/);
      expect(title).toMatch(
        /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/
      );
      expect(fullUuid).toBe(title);
    }

    // 3. Modal de Retificação (EventoRetificado) -> POST .../retificacoes com Idempotency-Key
    await page.getByTestId(`btn-retificar-${EVENTO_ABAST_ID}`).click();
    const modalRetificacao = page.getByTestId('modal-retificacao');
    await expect(modalRetificacao).toBeVisible();

    await page.getByTestId('input-retificacao-hodometro').fill('42250');
    await page
      .getByTestId('input-retificacao-motivo')
      .fill('Correção de hodômetro confirmada via cupom fiscal');
    await page.getByTestId('btn-confirmar-retificacao').click();

    await expect(modalRetificacao).toHaveCount(0);
    await expect(page.getByTestId('audit-success')).toBeVisible();
    await expect(page.getByTestId(`audit-row-${EVENTO_RETIFICACAO_ID}`)).toContainText(
      'Retificação'
    );

    const retifReq = captured.find(
      (r) =>
        r.method === 'POST' &&
        r.pathname === `/api/v1/gestao/eventos/${EVENTO_ABAST_ID}/retificacoes`
    );
    expect(retifReq).toBeDefined();
    expect(retifReq!.headers['idempotency-key']).toBeTruthy();
    expect(retifReq!.body).toEqual({
      motivo: 'Correção de hodômetro confirmada via cupom fiscal',
      novoHodometro: 42250,
    });

    // 4. Exportar CSV dispara GET /api/v1/gestao/auditoria/eventos/export
    const [download] = await Promise.all([
      page.waitForEvent('download'),
      page.getByTestId('btn-exportar-csv').click(),
    ]);
    expect(download.suggestedFilename()).toBe('auditoria-frota-2026-12.csv');

    const exportReq = captured.find(
      (r) => r.method === 'GET' && r.pathname === '/api/v1/gestao/auditoria/eventos/export'
    );
    expect(exportReq).toBeDefined();
  });
});
