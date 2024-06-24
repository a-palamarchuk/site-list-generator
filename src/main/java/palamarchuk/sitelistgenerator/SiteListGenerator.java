package palamarchuk.sitelistgenerator;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.commons.cli.CommandLine;
import org.apache.commons.cli.CommandLineParser;
import org.apache.commons.cli.DefaultParser;
import org.apache.commons.cli.HelpFormatter;
import org.apache.commons.cli.Options;
import org.apache.commons.cli.ParseException;

import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public class SiteListGenerator {
    private static final String SCRAPED = "scraped";
    private static final String VISITED = "visited";
    private static final String ORDER = "order";
    private static final String HELP = "help";
    private static final String SITE_LIST = "site-list";

    private final ObjectMapper mapper = new ObjectMapper();

    public static void main(String[] args) throws Exception {
        new SiteListGenerator().run(args);
    }
    private void run(String[] args) throws Exception {
        var optionsOpt = parseOptions(args);
        if (optionsOpt.isEmpty()) {
            return;
        }
        var options = optionsOpt.get();

        var visitedSites = loadVistedSites(options);
        print("Loaded " + visitedSites.size() + " visited web sites");

        var places = new ArrayList<JsonNode>();
        var noWebsitePlaces = new ArrayList<JsonNode>();
        loadPlaces(options, visitedSites, places, noWebsitePlaces);
        print("Filtered scraped places down to " + places.size());
        print("and " + noWebsitePlaces.size() + " without websites");

        print("Node type: " + visitedSites);
    }

    private void loadPlaces(SLGOptions options, Set<String> visitedSites,
            List<JsonNode> placesOut, List<JsonNode> noWebsitePlacesOut) throws IOException {
        JsonNode root = mapper.readTree(options.scrapedPlaces);
        print("Loaded " + root.size() + " scraped places");
        for (var n: root) {
            JsonNode title = n.get("title");
            JsonNode websiteNode = n.get("website");
            if (websiteNode == null || websiteNode.isNull()) {
                noWebsitePlacesOut.add(n);
                continue;
            }
            URI uri;
            var website = websiteNode.asText();
            var urlPrefix = "/url?q=";
            if (website.startsWith(urlPrefix)) {
                website = website.substring(urlPrefix.length());
            }
            try {
                uri = new URI(website);
            } catch (URISyntaxException e) {
                print("Failed to parse " + website + " for " + title + ", skipping");
                continue;
            }
            String scheme = uri.getScheme();
            if (scheme == null || !scheme.equals("https") && !scheme.equals("http")) {
                print("Unexpected scheme " + scheme + " in " + websiteNode + ", skipping it");
                continue;
            }
            String host = uri.getHost();
            String www = "www.";
            if (host.startsWith(www)) {
                host = host.substring(www.length());
            }
            if (!visitedSites.contains(host)) {
                placesOut.add(n);
            }
        }
    }

    private HashSet<String> loadVistedSites(SLGOptions options) throws IOException {
        JsonNode root = mapper.readTree(options.visitedSites);
        var visitedSites = new HashSet<String>();
        root.fieldNames().forEachRemaining(visitedSites::add);
        return visitedSites;
    }

    private Optional<SLGOptions> parseOptions(String[] args) throws IOException {
        var options = createOptions();
        try {
            CommandLine cl = ((CommandLineParser) new DefaultParser()).parse(options, args);
            if (cl.hasOption(HELP)) {
                printHelp(options);
                return Optional.empty();
            }

            var o = new SLGOptions();
            if (cl.hasOption(SCRAPED)) {
                String fileName = cl.getOptionValue(SCRAPED);
                o.scrapedPlaces = new FileReader(fileName);
                print("Loading Google Map scraping results from " + fileName);
            } else {
                printError("The parameter \"" + SCRAPED + "\" is required.", options);
                return Optional.empty();
            }

            if (cl.hasOption(VISITED)) {
                String fileName = cl.getOptionValue(VISITED);
                o.visitedSites = new FileReader(fileName);
                print("Loading visited web sites from " + fileName);
            } else {
                printError("The parameter \"" + VISITED + "\" is required.", options);
                return Optional.empty();
            }

            if (cl.hasOption(SITE_LIST)) {
                String fileName = cl.getOptionValue(SITE_LIST);
                o.siteList = new FileWriter(fileName);
                print("Writing sites to visit to " + fileName);
            } else {
                printError("The parameter \"" + SITE_LIST + "\" is required.", options);
                return Optional.empty();
            }

            return Optional.of(o);
        } catch (ParseException e) {
            print("Command line parsing failure: " + e.getMessage());
            return Optional.empty();
        }
    }

    private static Options createOptions() {
        var options = new Options();
        options.addOption("s", SCRAPED, true, "JSON file name with the output of the APIFY Google "
                + "Maps Scraper. Required.");
        options.addOption("v", VISITED, true,"JSON file name with the output of the VisitLogger "
                + "browser extension with a list of already visited sites. Required. The already "
                + "visited sites in the Scraper output will be skipped.");
        options.addOption("o", ORDER, true, "If specified the place entries in the output HTML "
                + "file should be ordered by a distance to the specified coordinates. Optional. "
                + "The value is two floating point numbers showing XXX, for example XXX.");
        options.addOption("l", SITE_LIST, true, "The name of the HTML file to generate with the "
                + "list of web sites to visit. Required.");
        options.addOption("h", HELP, false, "Print this message and exit. Optional.");
        return options;
    }

    private void printError(String message, Options options) {
        print("ERROR: " + message);
        print("");
        printHelp(options);
    }

    private void print(String s) {
        System.out.println(s);
    }

    private void printHelp(Options options) {
        HelpFormatter formatter = new HelpFormatter();
        formatter.setWidth(100);

        String header = "Searches companies by keywords in the specified area and writes their ids "
                + "to the output file.";
        formatter.printHelp("gmSearch", header, options, null);
    }

    private static class SLGOptions {
        Reader scrapedPlaces;
        Reader visitedSites;
        Writer siteList;
    }
}