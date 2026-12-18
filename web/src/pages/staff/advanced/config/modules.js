import billing from './billing.json';
import smart from './smartTools.json';
import operations from './operations.json';
import reports from './reportsSettings.json';

const pricingViews = smart.filter((v) => v.key === 'pricing' || v.key === 'rules');

export default {
  Billing: billing,
  'Smart tools': smart,
  Operations: operations,
  'Reports & settings': [...reports, ...pricingViews],
};
