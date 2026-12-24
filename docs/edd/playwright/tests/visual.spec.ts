import { test, expect } from '@playwright/test';
import path from 'node:path';
import { pathToFileURL } from 'node:url';

const showcaseUrl = pathToFileURL(
  path.resolve(__dirname, '../../showcase/index.html')
).href;

test.describe('Camada 1 (Determinística) e Camada 2 (Regressão Visual) — Media Kit', () => {
  test('Mobile-first (390x844): zero overflow, alvos de toque >= 44px e baseline visual', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 390, height: 844 });
    await page.goto(showcaseUrl, { waitUntil: 'networkidle' });

    // 1. Presença dos blocos obrigatórios do contrato visual
    await expect(page.getByTestId('vehicle-status')).toBeVisible();
    await expect(page.getByTestId('patio-form-section')).toBeVisible();
    await expect(page.getByTestId('alert-abastecimento-divergencia')).toBeVisible();
    await expect(page.getByTestId('modal-confirmacao-imutavel')).toBeVisible();
    await expect(page.getByTestId('alert-cnh-vencida')).toBeVisible();

    // 2. Zero overflow horizontal no documento
    const overflow = await page.evaluate(() => ({
      scrollWidth: document.documentElement.scrollWidth,
      innerWidth: window.innerWidth,
    }));
    expect(overflow.scrollWidth).toBeLessThanOrEqual(overflow.innerWidth);

    // 3. Área de toque >= 44px em todos os botões mobile
    const buttons = page.locator('button.btn');
    const count = await buttons.count();
    expect(count).toBeGreaterThanOrEqual(4);

    for (let i = 0; i < count; i++) {
      const box = await buttons.nth(i).boundingBox();
      expect(box).not.toBeNull();
      expect(box!.height).toBeGreaterThanOrEqual(44);
      expect(box!.width).toBeGreaterThanOrEqual(44);
    }

    // 4. Camada 2: Regressão visual contra baseline versionado
    await expect(page).toHaveScreenshot('showcase-mobile-390x844.png', {
      fullPage: true,
    });
  });

  test('Desktop (1280x800): tabela de auditoria com UUID curto + tooltip, zero overflow e baseline visual', async ({
    page,
  }) => {
    await page.setViewportSize({ width: 1280, height: 800 });
    await page.goto(showcaseUrl, { waitUntil: 'networkidle' });

    // 1. Zero overflow horizontal na página desktop
    const overflow = await page.evaluate(() => ({
      scrollWidth: document.documentElement.scrollWidth,
      innerWidth: window.innerWidth,
    }));
    expect(overflow.scrollWidth).toBeLessThanOrEqual(overflow.innerWidth);

    // 2. UUIDs curtos com tooltip completo (title e data-full-uuid)
    const uuidChips = page.getByTestId('uuid-chip');
    const chipCount = await uuidChips.count();
    expect(chipCount).toBeGreaterThanOrEqual(3);

    for (let i = 0; i < chipCount; i++) {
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

    // 3. Camada 2: Regressão visual contra baseline versionado
    await expect(page).toHaveScreenshot('showcase-desktop-1280x800.png', {
      fullPage: true,
    });
  });
});
