import { expect, test } from '@playwright/test';
import type { Browser, BrowserContext, Locator, Page } from '@playwright/test';

// One story told in order: the catalogue is stocked, a pharmacy registers and is approved, it lists a
// medicine, a visitor finds it and reports it, and the administrator closes the report.
// Each person has their own browser context, so their sign-ins stay apart.
test.describe.configure({ mode: 'serial' });

const STAFF_SUBJECT = 'e2e-staff';
const PHARMACY = 'Lakeview Pharmacy';
const MEDICINE = 'Panadol';

let admin: Page;
let staff: Page;
let visitor: Page;
const contexts: BrowserContext[] = [];

/** One browser context and page per person. The fake identity provider signs in whoever the cookie names. */
async function person(browser: Browser, subject: string | null): Promise<Page> {
  const context = await browser.newContext();
  if (subject) {
    await context.addCookies([{ name: 'e2e_subject', value: subject, domain: 'localhost', path: '/' }]);
  }
  contexts.push(context);
  return context.newPage();
}

/** Opens a page that needs sign-in. Tokens live in memory only, so every fresh load signs in again. */
async function open(page: Page, path: string, expected: Locator): Promise<void> {
  await page.goto(path);
  const signIn = page.getByRole('button', { name: 'Sign in to continue' });
  await expect(signIn.or(expected)).toBeVisible();
  if (await signIn.isVisible()) {
    await signIn.click();
  }
  await expect(expected).toBeVisible();
}

test.beforeAll(async ({ browser }) => {
  admin = await person(browser, process.env.E2E_ADMIN_SUBJECT ?? 'e2e-admin');
  staff = await person(browser, STAFF_SUBJECT);
  visitor = await person(browser, null);
});

test.afterAll(async () => {
  await Promise.all(contexts.map((context) => context.close()));
});

test('an administrator adds a medicine to the catalogue', async () => {
  await open(admin, '/admin/medicines', admin.getByRole('button', { name: 'Add a medicine' }));
  await admin.getByRole('button', { name: 'Add a medicine' }).click();
  const form = admin.getByRole('form', { name: 'Add a medicine' });
  await form.getByLabel('Name', { exact: true }).fill(MEDICINE);
  await form.getByLabel('Generic name (optional)').fill('Paracetamol');
  await form.getByLabel('Strength (optional)').fill('500 mg');
  await form.getByLabel('Dosage form (optional)').fill('Tablet');
  await form.getByRole('button', { name: 'Add medicine' }).click();
  await expect(admin.getByRole('article', { name: MEDICINE })).toBeVisible();
});

test('pharmacy staff are kept out of the administrator pages', async () => {
  await open(staff, '/admin/pharmacies', staff.getByText('This page is for administrators'));
});

test('pharmacy staff register a pharmacy and wait for approval', async () => {
  await open(staff, '/my-pharmacy', staff.getByRole('heading', { name: 'Register your pharmacy' }));
  await staff.getByLabel('Pharmacy name').fill(PHARMACY);
  await staff.getByLabel('District').selectOption('Kandy');
  await staff.getByLabel('Town or city').selectOption('Gampola');
  await staff.getByLabel('Address').fill('12 Temple Road');
  await staff.getByRole('button', { name: 'Register pharmacy' }).click();
  await expect(staff.getByText('Waiting for approval')).toBeVisible();
});

test('the pharmacy does not appear in search before it is approved', async () => {
  await visitor.goto(`/?medicine=${MEDICINE}&location=Kandy`);
  await expect(visitor.getByText(`No pharmacy in Kandy lists ${MEDICINE}`)).toBeVisible();
});

test('an administrator approves the pharmacy', async () => {
  await open(admin, '/admin/pharmacies', admin.getByRole('article', { name: PHARMACY }));
  await admin.getByRole('article', { name: PHARMACY }).getByRole('button', { name: /^Approve/ }).click();
  await expect(admin.getByRole('article', { name: PHARMACY })).toBeHidden();
});

test('the pharmacy lists the medicine as available', async () => {
  const finder = staff.getByRole('searchbox', { name: 'Find a medicine to add' });
  await open(staff, '/my-pharmacy/medicines', finder);
  await finder.fill('Paracetamol');
  await staff.getByRole('button', { name: 'Search medicines' }).click();
  await staff.getByRole('list', { name: 'Search results' }).getByRole('button', { name: /^Mark available/ }).click();
  await expect(staff.getByRole('article', { name: MEDICINE })).toBeVisible();
});

test('a visitor finds the pharmacy and reports a mistake', async () => {
  await visitor.goto('/');
  await visitor.getByRole('searchbox', { name: 'Medicine' }).fill(MEDICINE);
  await visitor.getByRole('combobox', { name: 'Town, city or district' }).fill('Kandy');
  await visitor.getByRole('button', { name: 'Search' }).click();

  const result = visitor.getByRole('listitem').filter({ hasText: PHARMACY });
  await expect(result.getByText('Available', { exact: true })).toBeVisible();
  await result.getByRole('link', { name: PHARMACY }).click();

  await expect(visitor.getByRole('heading', { level: 1, name: PHARMACY })).toBeVisible();
  await visitor.getByRole('button', { name: new RegExp(`Report a mistake about ${MEDICINE}`) }).click();
  await visitor.getByRole('textbox', { name: 'Details' }).fill('They told me on the phone it is out of stock.');
  await visitor.getByRole('button', { name: 'Send report' }).click();
  await expect(visitor.getByText('Report sent. Thank you.')).toBeVisible();
});

test('an administrator resolves the report', async () => {
  await open(admin, '/admin/reports', admin.getByRole('article', { name: PHARMACY }));
  const report = admin.getByRole('article', { name: PHARMACY });
  await expect(report.getByText('They told me on the phone it is out of stock.')).toBeVisible();
  await report.getByRole('button', { name: /^Mark resolved/ }).click();
  await expect(admin.getByText('No open reports.')).toBeVisible();
});

test('signing out returns to a signed-out page', async () => {
  await staff.getByRole('button', { name: 'Sign out' }).click();
  await expect(staff.getByRole('button', { name: 'Sign in' })).toBeVisible();
});
