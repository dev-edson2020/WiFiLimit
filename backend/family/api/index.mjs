import { createStagingWebHandler, makeVercelRuntime } from '../staging-web.mjs';

let runtime;
const fetchHandler=createStagingWebHandler({getRuntime:()=>runtime??=makeVercelRuntime(process.env)});
export default {fetch:fetchHandler};
