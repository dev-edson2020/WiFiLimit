import {createCommercialTestWebHandler,makeCommercialTestRuntime} from '../commercial-test-runtime.mjs';
let runtime;
export default {fetch:createCommercialTestWebHandler({getRuntime:()=>runtime??=makeCommercialTestRuntime(process.env)})};
